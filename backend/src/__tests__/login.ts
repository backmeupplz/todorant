import * as request from 'supertest'
import { Message } from 'telegraf/typings/telegram-types'
import { QrLoginModel } from '@/models/QrLoginModel'
import { Server } from 'http'
import { User, UserModel, getOrCreateUser } from '@/models/user'
import {
  accessTokenSpy,
  botGetChatSpy,
  botSendMessageSpy,
  completeUser,
  decodeSpy,
  dropMongo,
  facebookApiSpy,
  startKoa,
  stopServer,
  transformToBeEqual,
  verifyAppleTokenSpy,
  verifyTelegramPayloadSpy,
} from '@/__tests__/testUtils'
import { app } from '@/app'
import { createHash } from 'crypto'
import { runMongo, stopMongo } from '@/models/index'
import { telegramLoginRequests } from '@/controllers/login'
import { testMongoUri } from '@/__tests__/testMongo'
import { v4 as uuid } from 'uuid'
import MockAdapter from 'axios-mock-adapter'
import axios from 'axios'

describe('Login endpoint', () => {
  const axiosMock = new MockAdapter(axios)
  let server: Server

  beforeAll(async () => {
    await runMongo(testMongoUri())
    server = await startKoa(app)
  })

  beforeEach(async () => {
    await dropMongo()
  })

  afterAll(async () => {
    await stopMongo()
    await stopServer(server)
  })

  it('should return user for valid /facebook request', async () => {
    facebookApiSpy.mockImplementation((st, fn: (boolean, User) => void) => {
      const user = {
        name: 'Default Name',
        email: 'defaultname@gmail.com',
        id: '12345',
      }
      fn(false, user)
    })
    const response = await request(server)
      .post('/login/facebook')
      .send({ accessToken: 'test' })
    const { created, user } = await getOrCreateUser({
      name: 'Default Name',
      facebookId: '12345',
    })
    const strippedUser = user.stripped(true) as User
    expect(created || !user).toBe(false)
    expect(response.body).toStrictEqual(transformToBeEqual(strippedUser))
  })

  it('should return user for valid /telegram request', async () => {
    verifyTelegramPayloadSpy.mockImplementation((data) => {
      return data
    })
    const response = await request(server)
      .post('/login/telegram')
      .send({
        id: 12345,
        hash: 'string',
        auth_date: String(Math.floor(Date.now() / 1000)),
        first_name: 'Default',
        last_name: 'Name',
      })
    const { created, user } = await getOrCreateUser({
      name: 'Default Name',
      telegramId: '12345',
    })
    const strippedUser = user.stripped(true) as User
    expect(created || !user).toBe(false)
    expect(response.body).toStrictEqual(transformToBeEqual(strippedUser))
  })

  it('should return user for valid /google request', async () => {
    axiosMock
      .onGet('https://www.googleapis.com/oauth2/v3/tokeninfo?id_token=test')
      .reply(200, {
        name: 'Default Name',
        email: 'defaultname@gmail.com',
        email_verified: 'true',
        aud: '167486246043-304ktl4ng8njc185ov1f7vdoafj4gke8.apps.googleusercontent.com',
      })
    const response = await request(server)
      .post('/login/google')
      .send({ accessToken: 'test' })
    const { created, user } = await getOrCreateUser({
      name: 'Default Name',
      email: 'defaultname@gmail.com',
    })
    const strippedUser = user.stripped(true) as User
    expect(created || !user).toBe(false)
    expect(response.body).toStrictEqual(transformToBeEqual(strippedUser))
  })

  it('should return user for valid /google-firebase request', async () => {
    axiosMock
      .onGet('https://www.googleapis.com/oauth2/v3/tokeninfo?access_token=test')
      .reply(200, {
        // The old web app's client, from Todorant's other Google project
        aud: '599005831909-krrl1m3k011n7qdrkv1voio9cgdv7a0t.apps.googleusercontent.com',
      })
      .onGet(`https://www.googleapis.com/oauth2/v3/userinfo`, {
        headers: {
          Authorization: `Bearer test`,
        },
      })
      .reply(200, {
        name: 'Default Name',
        email: 'defaultname@gmail.com',
        email_verified: true,
      })
    const response = await request(server)
      .post('/login/google-firebase')
      .send({ accessToken: 'test' })
    const { created, user } = await getOrCreateUser({
      name: 'Default Name',
      email: 'defaultname@gmail.com',
    })
    const strippedUser = user.stripped(true) as User
    expect(created || !user).toBe(false)
    expect(response.body).toStrictEqual(transformToBeEqual(strippedUser))
  })

  it('should return user for valid /anonymous request', async () => {
    const response = await request(server).post('/login/anonymous').send()
    const { created, user } = await getOrCreateUser({
      name: 'Default Name',
      anonymousToken: response.body.anonymousToken,
    })
    const strippedUser = user.stripped(true) as User
    expect(created || !user).toBe(false)
    expect(response.body).toStrictEqual(transformToBeEqual(strippedUser))
  })

  it('should return user for valid /apple request', async () => {
    accessTokenSpy.mockImplementation(
      () =>
        new Promise((resolve) =>
          resolve({
            expires_in: 31415,
            access_token: 'berry',
            refresh_token: 'cute',
            id_token: 'sweet',
            token_type: 'bearer',
          })
        )
    )
    axiosMock.onGet('https://appleid.apple.com/auth/token').reply(200)
    decodeSpy.mockImplementation(() => {
      return {
        sub: 'honey',
        email: 'defaultname@gmail.com',
      }
    })
    const response1 = await request(server)
      .post('/login/apple')
      .send({
        user: {
          name: {
            firstName: 'Default',
            lastName: 'Name',
          },
        },
        code: {
          _config: { redirect_uri: 'a.a', client_id: 'b.b' },
        },
        client: 'ios',
        fromApple: true,
      })
    const response2 = await request(server)
      .post('/login/apple')
      .send({
        code: {
          _config: { redirect_uri: 'a.a', client_id: 'b.b' },
        },
        client: 'ios',
        fromApple: true,
      })
    const user = await UserModel.findOne({
      appleSubId: 'honey',
    })
    const strippedUser = user.stripped(true) as User
    expect(!user).toBe(false)
    expect(response1.body).toStrictEqual({
      ...strippedUser,
      delegatesUpdatedAt: strippedUser.delegatesUpdatedAt.toJSON(),
      createdAt: strippedUser.createdAt.toJSON(),
      updatedAt: strippedUser.updatedAt.toJSON(),
      _id: strippedUser._id.toString(),
    })
    expect(response2.body).toStrictEqual(transformToBeEqual(strippedUser))
  })

  it('should give each nameless /apple account its own delegate invite token', async () => {
    accessTokenSpy.mockImplementation(async () => ({
      expires_in: 31415,
      access_token: 'berry',
      refresh_token: 'cute',
      id_token: 'sweet',
      token_type: 'bearer',
    }))
    // No `user` in the body: the branch that saves a bare 'Unidentified Apple' account without
    // an explicit delegateInviteToken, so the schema default has to differ per document
    const bodies = []
    for (const sub of ['apple-one', 'apple-two']) {
      decodeSpy.mockImplementation(() => ({ sub }))
      const response = await request(server)
        .post('/login/apple')
        .send({
          code: { _config: { redirect_uri: 'a.a', client_id: 'b.b' } },
          client: 'ios',
        })
      expect(response.status).toBe(200)
      bodies.push(response.body)
    }
    const users = await UserModel.find({
      appleSubId: { $in: ['apple-one', 'apple-two'] },
    })
    expect(users).toHaveLength(2)
    const tokens = users.map((user) => user.delegateInviteToken)
    expect(tokens.every((token) => /^[a-zA-Z0-9]{16}$/.test(token))).toBe(true)
    expect(new Set(tokens).size).toBe(2)
    expect(new Set(bodies.map((body) => body.delegateInviteToken))).toEqual(
      new Set(tokens)
    )
  })

  it('should return user for valid /apple-firebase request', async () => {
    verifyAppleTokenSpy.mockImplementation(async () => {
      return {
        sub: 'honey',
        email: 'defaultname@gmail.com',
      }
    })
    const response = await request(server)
      .post('/login/apple-firebase')
      .send({
        name: 'Default Name',
        credential: {
          oauthIdToken: 'cute',
        },
      })
    const user = await UserModel.findOne({
      appleSubId: 'honey',
    })
    const strippedUser = user.stripped(true) as User
    expect(!user).toBe(false)
    expect(response.body).toStrictEqual(transformToBeEqual(strippedUser))
  })

  it('should return user for valid /telegram-mobile request', async () => {
    const qrUuid = uuid()
    await new QrLoginModel({ uuid: qrUuid }).save()
    const tgChat = {
      type: 'private' as const,
      first_name: 'Default',
      last_name: 'Name',
    }
    botGetChatSpy.mockImplementation((id: number) => {
      return new Promise((resolve) => {
        return resolve({
          id,
          ...tgChat,
        })
      })
    })
    botSendMessageSpy.mockImplementation((id: number, text) => {
      return new Promise((resolve) => {
        // telegraf 3.40 types Message as every kind of message at once, so a text message needs the cast
        return resolve({
          message_id: id,
          date: 3141529,
          chat: {
            id,
            ...tgChat,
          },
          text,
        } as Message)
      })
    })
    const response = await request(server).post('/login/telegram_mobile').send({
      id: 12345,
      uuid: qrUuid,
    })
    const loginRequest = telegramLoginRequests[qrUuid]
    const { created, user } = await getOrCreateUser({
      name: 'Default Name',
      telegramId: '12345',
    })
    const strippedUser = user.stripped(true) as User
    expect(created || !user).toBe(false)
    expect(loginRequest.user).toStrictEqual(strippedUser)
    expect(response.status).toBe(204)
    expect(botGetChatSpy).toHaveBeenCalledWith(12345)
    expect(botGetChatSpy).toHaveReturned()
    expect(botSendMessageSpy).toHaveBeenCalled()
    expect(botSendMessageSpy).toHaveReturned()
  })

  it('should return user for valid /telegram_mobile_check request', async () => {
    const { user } = await getOrCreateUser(completeUser)
    const qrUuid = uuid()
    await new QrLoginModel({ uuid: qrUuid }).save()
    await QrLoginModel.findOneAndUpdate({ uuid: qrUuid }, { token: user.token })
    telegramLoginRequests[qrUuid] = {
      user: user.stripped(true) as User,
      allowed: true,
    }
    const response = await request(server)
      .post('/login/telegram_mobile_check')
      .send({
        uuid: qrUuid,
      })
    const strippedUser = telegramLoginRequests[qrUuid].user
    expect(response.body.user).toStrictEqual(transformToBeEqual(strippedUser))
  })

  it('should return user for valid /token request', async () => {
    const { user } = await getOrCreateUser(completeUser)
    const response = await request(server)
      .post('/login/token')
      .send({ token: user.token })
    const strippedUser = user.stripped(true) as User
    expect(response.body).toStrictEqual(transformToBeEqual(strippedUser))
  })

  it('should redirect and return success for valid /apple_login_result request', async () => {
    const response = await request(server)
      .post('/login/apple_login_result')
      .send({ id_token: 'honey', user: 'Default Name' })
    expect(response.header.location).toBe(
      'https://todorant.com/#/apple_login_result#?id_token=honey&user=%22Default%20Name%22'
    )
    expect(response.text).toBe('Success!')
  })

  it('should return uuid for valid /generate_uuid request', async () => {
    const response = await request(server).get('/login/generate_uuid').send()
    expect(response.body.uuid).toBeDefined()
  })

  it('should update uuid for valid /qr_token request', async () => {
    const { token } = (await getOrCreateUser(completeUser)).user
    const qrUuid = uuid()
    await new QrLoginModel({ uuid: qrUuid }).save()
    const result = await request(server)
      .post('/login/qr_token')
      .set('token', token)
      .send({ uuid: qrUuid })
    expect((await QrLoginModel.findOne({ uuid: qrUuid })).token).toBe(token)
    expect(result.status).toBe(204)
  })

  it('should return token for valid /qr_check request', async () => {
    const { token } = (await getOrCreateUser(completeUser)).user
    const qrUuid = uuid()
    await new QrLoginModel({ uuid: qrUuid }).save()
    await QrLoginModel.findOneAndUpdate({ uuid: qrUuid }, { token })
    const response = await request(server)
      .post('/login/qr_check')
      .send({ uuid: qrUuid })
    expect(response.body).toStrictEqual({ token })
  })

  it('should hand a secret-bound QR token only to the secret holder, once', async () => {
    const { token } = (await getOrCreateUser(completeUser)).user
    const secret = 'browser-secret'
    const hash = createHash('sha256').update(secret).digest('hex')
    const { uuid: qrUuid } = (
      await request(server).get(`/login/generate_uuid?hash=${hash}`)
    ).body
    await QrLoginModel.findOneAndUpdate({ uuid: qrUuid }, { token })
    const check = (body: object) =>
      request(server).post('/login/qr_check').send(body)
    // Someone who only saw the code gets nothing
    expect((await check({ uuid: qrUuid })).body).toStrictEqual({})
    expect((await check({ uuid: qrUuid, secret: 'guess' })).body).toStrictEqual(
      {}
    )
    expect((await check({ uuid: qrUuid, secret })).body).toStrictEqual({
      token,
    })
    // …and nobody gets it again
    expect((await check({ uuid: qrUuid, secret })).body).toStrictEqual({})
  })
})
