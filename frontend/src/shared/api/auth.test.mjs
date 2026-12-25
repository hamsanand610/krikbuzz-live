import assert from 'node:assert/strict'
import test from 'node:test'
import { createAuth } from './auth.ts'

test('session stays in memory and clears on rejected token or failed logout', async t => {
  const user = { id: 'id', role: 'FAN', name: 'Test', email: 'test@example.org' }
  const original = globalThis.location
  globalThis.location = new URL('http://localhost/')
  t.after(() => { globalThis.location = original })
  const calls = []
  t.mock.method(globalThis, 'fetch', async (url, init) => {
    calls.push([url, init])
    if (url.endsWith('/logout')) throw new Error('offline')
    if (url.endsWith('/private')) return new Response(null, { status: 401 })
    return Response.json({ token: 'test-only', user })
  })
  const auth = createAuth()
  const changes = []
  const stop = auth.subscribe(value => changes.push(value))
  const input = { email: user.email, password: crypto.randomUUID() }
  await auth.signup({ ...input, name: user.name })
  assert.deepEqual(auth.user, user)
  await assert.rejects(auth.request('https://invalid.example'))
  await auth.request('/api/private')
  assert.equal(calls[1][1].headers.get('Authorization'), 'Bearer test-only')
  assert.equal(auth.user, undefined)
  await auth.login(input)
  await assert.rejects(auth.logout())
  assert.equal(auth.user, undefined)
  assert.deepEqual(changes, [undefined, user, undefined, user, undefined])
  stop()
})
