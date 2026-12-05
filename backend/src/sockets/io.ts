import * as SocketIO from 'socket.io'
import { createServer } from 'http'

export const socketServer = createServer()
// A variable, not a literal: @types/socket.io doesn't know engine.io 3.6.3's maxBufferedChunks
const options = {
  // 50 MB: bounded (was 9e10), still far above any legit v1 sync push
  maxHttpBufferSize: 5e7,
  // engine.io 3.6.3 also caps a message at 10000 network chunks, ~14 MB at 1.4 KB a chunk:
  // keep the 50 MB limit above for a push that arrives in small pieces
  maxBufferedChunks: 5e4,
  pingTimeout: 30000,
}
export const io = SocketIO(socketServer, options)
