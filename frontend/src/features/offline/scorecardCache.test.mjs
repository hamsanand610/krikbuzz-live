import assert from 'node:assert/strict'
import test from 'node:test'
import { buildSafeSnapshot, formatRelativeAge, shouldReplaceSnapshot } from './scorecardCache.ts'

test('stale snapshots never overwrite newer cycle or sequence', () => {
  const existing = { matchId: 'demo', cycle: 5, lastSeq: 120, syncedAt: 1000, match: {}, commentary: {} }
  assert.equal(shouldReplaceSnapshot(undefined, 1, 1), true)
  assert.equal(shouldReplaceSnapshot(existing, 5, 119), false)
  assert.equal(shouldReplaceSnapshot(existing, 4, 999), false)
  assert.equal(shouldReplaceSnapshot(existing, 5, 120), true)
  assert.equal(shouldReplaceSnapshot(existing, 5, 121), true)
  assert.equal(shouldReplaceSnapshot(existing, 6, 1), true)
})

test('bounded snapshot keeps only public scorecard data and trims history/commentary', () => {
  const history = Array.from({ length: 200 }, (_, i) => ({ seq: i + 1 }))
  const lastSix = Array.from({ length: 10 }, (_, i) => ({ seq: i + 1 }))
  const commentary = Object.fromEntries(
    Array.from({ length: 90 }, (_, i) => [i + 1, { text: `Line ${i + 1}`, provider: 'llamacpp' }]),
  )
  const snap = buildSafeSnapshot({ id: 'demo', cycle: 2, lastSeq: 200, history, lastSix }, commentary, 5000)
  assert.equal(snap.match.history.length, 120)
  assert.equal(snap.match.lastSix.length, 6)
  assert.equal(Object.keys(snap.commentary).length, 60)
  assert.equal(snap.commentary[90].text, 'Line 90')
  assert.equal(snap.commentary[1], undefined)
  assert.equal('token' in snap, false)
})

test('relative age formatting handles seconds, minutes, and hours', () => {
  const now = 10_000_000
  assert.equal(formatRelativeAge(now - 5_000, now), 'just now')
  assert.equal(formatRelativeAge(now - 30_000, now), '30s ago')
  assert.equal(formatRelativeAge(now - 60_000, now), '1 minute ago')
  assert.equal(formatRelativeAge(now - 125_000, now), '2 minutes ago')
  assert.equal(formatRelativeAge(now - 3_600_000, now), '1 hour ago')
  assert.equal(formatRelativeAge(now - 7_200_000, now), '2 hours ago')
})
