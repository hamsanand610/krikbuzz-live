import assert from 'node:assert/strict'
import test from 'node:test'
import { checkHealth } from './checkHealth.ts'

test('accepts the official public health response', async t => {
  const fetch = t.mock.method(globalThis, 'fetch', async () => Response.json({ status: 'ok' }))
  await checkHealth('/api/health', new AbortController().signal)
  const [path, options] = fetch.mock.calls[0].arguments
  assert.equal(path, '/api/health')
  assert.equal(options.credentials, 'omit')
  assert.equal(options.cache, 'no-store')
})

for (const [name, response] of [
  ['HTTP failure', () => Response.json({ status: 'ok' }, { status: 503 })],
  ['unexpected status', () => Response.json({ status: 'down' })],
  ['extra fields', () => Response.json({ status: 'ok', detail: 'unexpected' })],
  ['non-JSON content', () => new Response('{"status":"ok"}')],
  ['network failure', () => { throw new TypeError('offline') }],
]) {
  test('rejects ' + name, async t => {
    t.mock.method(globalThis, 'fetch', async () => response())
    await assert.rejects(checkHealth('/api/health', new AbortController().signal))
  })
}
