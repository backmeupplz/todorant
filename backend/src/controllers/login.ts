import * as randToken from 'rand-token'
import { Context } from 'koa'
import { Controller, Ctx, Flow, Get, Post } from 'koa-ts-controllers'
import { DocumentType } from '@typegoose/typegoose'
import { User, UserModel, getOrCreateUser } from '@/models/user'
import { appleAuthKey } from '@/helpers/appleAuthKey'
import {
  authenticate,
  getUserFromToken,
  sessionOnly,
} from '@/middlewares/authenticate'
import { bot } from '@/helpers/telegram'
import { decode } from 'jsonwebtoken'
import { Markup as m } from 'telegraf'
import { sign, verifyAppleToken } from '@/helpers/jwt'
import { verifyTelegramPayload } from '@/helpers/verifyTelegramPayload'
import axios from 'axios'
import Facebook = require('facebook-node-sdk')
import { QrLoginModel } from '@/models/QrLoginModel'
import { countSignup } from '@/models/campaignSignup'
import { createHash, createHmac } from 'crypto'
import { isApiToken } from '@/models/apiToken'
import { v4 as uuid } from 'uuid'

// eslint-disable-next-line @typescript-eslint/no-var-requires
const AppleAuth = require('apple-auth')

export const telegramLoginRequests = {} as {
  [index: string]: {
    user: User
    allowed?: boolean
  }
}

@Controller('/login')
export default class LoginController {
  @Post('/facebook')
  async facebook(@Ctx() ctx: Context) {
    const fbProfile: any = await verified(
      ctx,
      getFBUser(ctx.request.body.accessToken)
    )
    const { user, created } = await getOrCreateUser({
      name: fbProfile.name,

      email: fbProfile.email,
      facebookId: fbProfile.id,
    })
    if (created) await countSignup(ctx.request.body.campaign)
    return user.stripped(true)
  }

  @Post('/telegram')
  async telegram(@Ctx() ctx: Context) {
    // Telegram signs every field it sent: our own campaign isn't one of them
    const { campaign, ...data } = ctx.request.body
    // verify the data, and that it's fresh: a signed payload is a password that never expires
    if (
      !verifyTelegramPayload(data) ||
      !(Date.now() / 1000 - Number(data.auth_date) < 24 * 60 * 60)
    ) {
      return ctx.throw(403)
    }

    const { user, created } = await getOrCreateUser({
      name: `${data.first_name}${data.last_name ? ` ${data.last_name}` : ''}`,
      telegramId: data.id,
    })
    if (created) await countSignup(campaign)
    return user.stripped(true)
  }

  @Post('/google')
  async google(@Ctx() ctx: Context) {
    const accessToken = ctx.request.body.accessToken

    const userData: any = (
      await verified(
        ctx,
        axios(
          `https://www.googleapis.com/oauth2/v3/tokeninfo?id_token=${encodeURIComponent(
            accessToken
          )}`
        )
      )
    ).data
    if (!ownGoogleToken(userData.aud, userData.email_verified)) {
      return ctx.throw(403)
    }

    const { user, created } = await getOrCreateUser({
      name: userData.name,

      email: userData.email,
    })
    if (created) await countSignup(ctx.request.body.campaign)
    return user.stripped(true)
  }

  @Post('/google-firebase')
  async googleFirebase(@Ctx() ctx: Context) {
    const accessToken = ctx.request.body.accessToken
    const tokenInfo: any = (
      await verified(
        ctx,
        axios(
          `https://www.googleapis.com/oauth2/v3/tokeninfo?access_token=${encodeURIComponent(
            accessToken
          )}`
        )
      )
    ).data

    const userData: any = (
      await verified(
        ctx,
        axios.get(`https://www.googleapis.com/oauth2/v3/userinfo`, {
          headers: {
            Authorization: `Bearer ${accessToken}`,
          },
        })
      )
    ).data
    if (!ownGoogleToken(tokenInfo.aud, userData.email_verified)) {
      return ctx.throw(403)
    }

    const { user, created } = await getOrCreateUser({
      name: userData.name,

      email: userData.email,
    })
    if (created) await countSignup(ctx.request.body.campaign)
    return user.stripped(true)
  }

  @Post('/anonymous')
  async anonymous() {
    const { user } = await getOrCreateUser({
      name: 'Anonymous user',
      anonymousToken: randToken.generate(16),
    })
    return user.stripped(true)
  }

  @Post('/apple')
  async apple(@Ctx() ctx: Context) {
    const key = appleAuthKey()
    const appleAuth = new AppleAuth(
      {
        client_id:
          ctx.request.body.client && ctx.request.body.client === 'ios'
            ? 'com.todorant.app'
            : 'com.todorant.web',
        team_id: key.teamId,
        key_id: key.keyId,
        redirect_uri: 'https://todorant.com/apple_login_result',
        scope: 'name email',
      },
      key.privateKey,
      key.method
    )

    const response: any = await verified(
      ctx,
      appleAuth.accessToken(ctx.request.body.code)
    )
    const idToken = decode(response.id_token) as any

    const appleSubId = idToken.sub
    // Check if it is first request
    if (ctx.request.body.user) {
      const email = idToken.email
      const userJson =
        typeof ctx.request.body.user === 'string'
          ? JSON.parse(ctx.request.body.user)
          : ctx.request.body.user
      if (userJson.name) {
        if (userJson.name.firstName.includes('Optional')) {
          userJson.name.firstName = userJson.name.firstName
            .replace('Optional("', '')
            .replace('")', '')
        }
        if (userJson.name.lastName.includes('Optional')) {
          userJson.name.lastName = userJson.name.lastName
            .replace('Optional("', '')
            .replace('")', '')
        }
      }
      const name = userJson.name
        ? `${userJson.name.firstName}${
            userJson.name.lastName ? ` ${userJson.name.lastName}` : ''
          }`
        : undefined
      const params = {
        name: name || 'Unidentified Apple',
        appleSubId,
        email,
        delegateInviteToken: randToken.generate(16),
      } as any
      // Try to find this user
      let user = await UserModel.findOne({ appleSubId })
      if (user) {
        return user.stripped(true)
      }
      user = (await new UserModel({
        ...params,
        token: await sign(params),
      }).save()) as DocumentType<User>
      await countSignup(ctx.request.body.campaign)
      return user.stripped(true)
    } else {
      let user = await UserModel.findOne({ appleSubId })
      if (!user) {
        const params = {
          name: 'Unidentified Apple',
          appleSubId,
        } as any
        user = (await new UserModel({
          ...params,
          token: await sign(params),
        }).save()) as DocumentType<User>
        await countSignup(ctx.request.body.campaign)
      }
      return user.stripped(true)
    }
  }

  @Post('/apple-firebase')
  async appleFirebase(@Ctx() ctx: Context) {
    const idToken = (await verified(
      ctx,
      verifyAppleToken(
        ctx.request.body.credential?.oauthIdToken,
        'com.todorant.web'
      )
    )) as any

    const appleSubId = idToken.sub
    const email = idToken.email
    let name = 'Unidentified Apple'
    try {
      name =
        ctx.request.body.name ||
        ctx.request.body.user.providerData[0].displayName ||
        'Unidentified Apple'
    } catch {
      // Do nothing
    }

    let user = await UserModel.findOne({ appleSubId })
    if (user) {
      return user.stripped(true)
    }
    const params = {
      name,
      email,
      appleSubId,
      delegateInviteToken: randToken.generate(16),
    } as any
    user = (await new UserModel({
      ...params,
      token: await sign(params),
    }).save()) as DocumentType<User>
    await countSignup(ctx.request.body.campaign)

    return user.stripped(true)
  }

  @Post('/telegram_mobile')
  async telegramMobile(@Ctx() ctx: Context) {
    const { uuid, id } = ctx.request.body as {
      uuid: string
      id?: string
    }
    if (!uuid || !id) {
      return ctx.throw(403, 'Invalid request')
    }
    try {
      const telegramUser = await bot.telegram.getChat(id)
      if (telegramUser.type !== 'private') {
        throw new Error('Chat is not private')
      }

      const { user } = await getOrCreateUser({
        name: `${telegramUser.first_name}${
          telegramUser.last_name ? ` ${telegramUser.last_name}` : ''
        }`,
        telegramId: `${telegramUser.id}`,
      })
      const dbuser = user
      await bot.telegram.sendMessage(
        id,
        user.telegramLanguage === 'ru'
          ? 'Кто-то пытается зайти через ваш Телеграм в Тудурант. Не нажимайте "Разрешить", если это не вы!'
          : 'Somebody wants to log in to your account on Todorant. Do not press "Allow" if it wasn\'t you!',
        {
          reply_markup: m.inlineKeyboard([
            m.callbackButton(
              user.telegramLanguage === 'ru' ? 'Разрешить' : 'Allow',
              `lta~${uuid}`
            ),
            m.callbackButton(
              user.telegramLanguage === 'ru' ? 'Запретить' : 'Reject',
              `ltr~${uuid}`
            ),
          ]),
        }
      )
      telegramLoginRequests[uuid] = {
        user: dbuser.stripped(true) as User,
      }
      return
    } catch (err) {
      return ctx.throw(404, 'Cannot send message')
    }
  }

  @Post('/telegram_mobile_check')
  async telegramMobileCheck(@Ctx() ctx: Context) {
    const { uuid } = ctx.request.body as {
      uuid: string
    }
    if (!uuid) {
      return ctx.throw(403, 'Invalid request')
    }
    try {
      const result = telegramLoginRequests[uuid]
      if (!result) {
        return ctx.throw(404, 'No request found')
      }
      return {
        allowed: result.allowed,
        user: result.allowed ? result.user : undefined,
      }
    } catch (err) {
      return ctx.throw(new Error())
    }
  }

  @Post('/token')
  async token(@Ctx() ctx: Context) {
    const token = ctx.request.body.token
    if (!token) {
      return ctx.throw(403)
    }
    const user = await getUserFromToken(token)
    if (!user) return ctx.throw(403)
    // An API token gets the profile, never the credentials that would sign in as the account
    return user.stripped(true, !isApiToken(token))
  }

  @Post('/apple_login_result')
  async appleLoginResult(@Ctx() ctx: Context) {
    const { id_token, user, state } = ctx.request.body
    const userArg = user ? `&user=${JSON.stringify(user)}` : ''
    // Apple echoes the state the web sent: the web checks it's the one it made (login CSRF)
    const stateArg = state ? `&state=${encodeURIComponent(state)}` : ''
    ctx.redirect(
      `https://todorant.com/#/apple_login_result#?id_token=${id_token}${userArg}${stateArg}`
    )
    return 'Success!'
  }

  @Get('/generate_uuid')
  async generateQrUuid(@Ctx() ctx: Context) {
    const qrUuid = uuid()
    // The QR code itself is visible to anyone near the screen: browsers that send ?hash=sha256(secret)
    // bind the code to themselves, so only the secret's holder can collect the token
    const hash = ctx.query.hash
    const secretHash =
      typeof hash === 'string' && /^[a-f0-9]{64}$/.test(hash) ? hash : undefined
    await new QrLoginModel({ uuid: qrUuid, secretHash }).save()
    return { uuid: qrUuid }
  }

  @Post('/qr_token')
  @Flow([authenticate, sessionOnly])
  async setQrToken(@Ctx() ctx: Context) {
    const qrUuid = ctx.request.body.uuid
    const token = ctx.headers.token
    // A string, not a query operator that matches someone else's code
    if (typeof qrUuid !== 'string' || !token) {
      return ctx.throw(403)
    }
    await QrLoginModel.findOneAndUpdate({ uuid: qrUuid }, { token })
    ctx.status = 200
  }

  @Post('/qr_check')
  async checkQrLogin(@Ctx() ctx: Context) {
    const qrUuid = ctx.request.body.uuid
    // A string: `{"$ne": null}` would hand out the token of whoever scanned a code last
    if (typeof qrUuid !== 'string') {
      return ctx.throw(403)
    }
    const qrLogin = await QrLoginModel.findOne({ uuid: qrUuid })
    if (!qrLogin?.token) return {}
    if (qrLogin.secretHash) {
      const secret = ctx.request.body.secret
      const hash =
        typeof secret === 'string' &&
        createHash('sha256').update(secret).digest('hex')
      if (hash !== qrLogin.secretHash) return {}
      // One use: nobody can collect the token again after the browser did
      await QrLoginModel.deleteOne({ uuid: qrUuid })
    }
    return { token: qrLogin.token }
  }
}

bot.action(/lta~.+/, async (ctx) => {
  await ctx.deleteMessage()
  telegramLoginRequests[ctx.callbackQuery.data.replace('lta~', '')].allowed =
    true
})

bot.action(/ltr~.+/, async (ctx) => {
  await ctx.deleteMessage()
  telegramLoginRequests[ctx.callbackQuery.data.replace('ltr~', '')].allowed =
    false
})

/**
 * Google tokens must be issued to one of Todorant's own OAuth clients (its Google Cloud projects: the
 * apps' and the old web's): any other app's token for the same person would log in as them.
 * Unverified emails don't count either.
 */
const ownGoogleToken = (audience: unknown, emailVerified: unknown) =>
  /^(167486246043|599005831909)-[\w-]+\.apps\.googleusercontent\.com$/.test(
    String(audience)
  ) && String(emailVerified) === 'true'

/** A token the provider rejects is a 401; the provider being down or unreachable stays a 5xx */
async function verified<T>(ctx: Context, check: Promise<T>): Promise<T> {
  try {
    return await check
  } catch (error) {
    const { response, code } = (error || {}) as {
      response?: { status: number }
      code?: unknown
    }
    // HTTP errors carry the provider's status; network errors a string code (ECONNRESET, …)
    if (response ? response.status >= 500 : typeof code === 'string')
      throw error
    return ctx.throw(401, 'Invalid token')
  }
}

function getFBUser(accessToken: string) {
  return new Promise((res, rej) => {
    const fb = new Facebook({
      appID: process.env.FACEBOOK_APP_ID,
      secret: process.env.FACEBOOK_APP_SECRET,
    })
    fb.setAccessToken(accessToken)
    // Facebook only accepts the proof for tokens issued to this app: a token another app got for
    // the same person (it has their email) can't log in as them
    const proof = createHmac('sha256', process.env.FACEBOOK_APP_SECRET || '')
      .update(String(accessToken))
      .digest('hex')
    fb.api(`/me?fields=name,email,id&appsecret_proof=${proof}`, (err, user) => {
      return err ? rej(err) : res(user)
    })
  })
}
