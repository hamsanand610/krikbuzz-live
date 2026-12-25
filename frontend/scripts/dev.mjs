import { existsSync, unwatchFile, watchFile } from 'node:fs'
import { createServer } from 'vite'

const [signal, port] = process.argv.slice(2)
if (!signal || !port) throw new Error('Missing local launcher settings')

const server = await createServer({
  server: { host: '127.0.0.1', port: Number(port), strictPort: true },
})
await server.listen()

async function checkSignal() {
  if (!existsSync(signal)) return
  unwatchFile(signal)
  await server.close()
}

watchFile(signal, { interval: 1000 }, checkSignal)
await checkSignal()
