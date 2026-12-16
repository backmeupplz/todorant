import { Context } from 'koa'
import { Controller, Ctx, Post } from 'koa-ts-controllers'
import { admins } from '@/helpers/telegram/admins'
import { bot } from '@/helpers/report'
import { first } from '@/helpers/first'
import { getUserFromToken } from '@/middlewares/authenticate'

@Controller('/feedback')
export default class FeedbackController {
  @Post('/')
  async feedback(@Ctx() ctx: Context) {
    let name = `Not registered`
    const token = first(ctx.headers.token)
    if (token && token !== 'undefined') {
      const user = await getUserFromToken(token)
      if (user) {
        name = `${user._id}, ${user.name}`
      }
    }

    bot.telegram.sendMessage(
      admins[0],
      `#feedback ${name}

${JSON.stringify(ctx.request.body.state)}`
    )
    ctx.status = 200
  }
}
