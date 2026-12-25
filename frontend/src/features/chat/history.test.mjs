import test from 'node:test'
import assert from 'node:assert/strict'
import { mergeChat } from './history.ts'

test('late history, duplicate frames and reconnects keep the newest 50 once', () => {
  const rows = Array.from({ length: 60 }, (_, i) => ({ id: String(i), createdAt: i }))
  const live = mergeChat(rows.slice(55), rows.slice(5, 57))
  assert.deepEqual(mergeChat(live, rows.slice(0, 50)), rows.slice(10))
  assert.deepEqual(mergeChat(live, rows.slice(10)), live)
})
