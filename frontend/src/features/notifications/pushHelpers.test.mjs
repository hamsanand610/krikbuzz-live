import assert from 'node:assert/strict'
import test from 'node:test'
import { isPushSupported, urlBase64ToUint8Array } from './pushHelpers.ts'

test('detects Web Push capability safely', () => {
  assert.equal(isPushSupported({}, {}), false)
  assert.equal(isPushSupported({ Notification: {}, PushManager: {} }, { serviceWorker: {} }), true)
})

test('decodes base64url VAPID public key to Uint8Array', () => {
  const bytes = urlBase64ToUint8Array('SGVsbG8td29ybGRf')
  assert.ok(bytes instanceof Uint8Array)
  assert.equal(bytes.length, 12)
})
