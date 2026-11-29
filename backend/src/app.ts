// Setup typegoose
import { Severity, setGlobalOptions } from '@typegoose/typegoose'
setGlobalOptions({
  options: {
    allowMixed: Severity.ALLOW,
  },
})
// Get environment variables
import * as dotenv from 'dotenv'
dotenv.config({ path: `${process.cwd()}/.env` })
// The rest of dependencies
import '@/sockets'
import 'reflect-metadata'
import * as Koa from 'koa'
import * as Router from 'koa-router'
import * as bodyParser from 'koa-bodyparser'
import * as cors from '@koa/cors'
import * as logger from 'koa-logger'
import * as mount from 'koa-mount'
import * as serve from 'koa-static'
import { bootstrapControllers } from 'koa-ts-controllers'
import { handleMongoErrors } from '@/middlewares/handleMongoErrors'
import { v2 } from '@/v2/http'

export const app = new Koa()
// ctx.ip is the client's (the per-IP sign-in and sign-up limits), not the reverse proxy's: by default the last
// X-Forwarded-For hop, the one the proxy added. PROXY_IP_HEADER=X-Real-IP reads that header instead, for proxies
// that overwrite it on every request: Tugport does, also behind Cloudflare, whose edge is the last XFF hop there.
// ponytail: without a proxy a client can pick its own IP, leaving the per-address limits; add a TRUST_PROXY
// switch if bare-port servers need it
app.proxy = true
app.proxyIpHeader = process.env.PROXY_IP_HEADER?.trim() || 'X-Forwarded-For'
app.maxIpsCount = 1
;(async () => {
  try {
    const router = new Router()

    await bootstrapControllers(app, {
      router,
      basePath: '/',
      controllers: [__dirname + '/controllers/*'],
      disableVersioning: true,
      flow: [logger(), handleMongoErrors],
    })

    // Run app
    app.use(cors({ origin: '*' }))
    app.use(bodyParser({ jsonLimit: '100mb' }))
    app.use(v2.routes())
    app.use(v2.allowedMethods())
    app.use(router.routes())
    app.use(router.allowedMethods())
    app.use(mount('/docs', serve('./docs/site')))
  } catch (err) {
    // Crash instead of serving 404s without CORS headers, so a broken deploy is visible
    console.error('Koa app starting error: ', err)
    process.exit(1)
  }
})()
