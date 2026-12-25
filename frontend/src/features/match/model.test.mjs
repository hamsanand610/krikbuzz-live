import { test } from 'node:test'
import assert from 'node:assert/strict'
import { advance, badge, overs, timeline, totals } from './model.ts'

const initial = { cycle: 1, lastSeq: 0, batting: [], bowling: [], history: [] }
function event(
  seq,
  legalBalls,
  bat,
  extra = 'NONE',
  additional = 0,
  cycle = 1,
  innings = 1,
  dismissal = null,
) {
  const legal = ['NONE', 'BYE', 'LEG_BYE'].includes(extra)
  const ball = {
    seq,
    cycle,
    innings,
    legal,
    striker: 'a',
    bowler: 'b',
    runs: bat + additional + Number(!legal),
    outcome: { bat, extra, additional, dismissal },
  }
  return { seq, ball, innings: innings === 1 ? [{ legalBalls }] : [{ legalBalls: 1 }, { legalBalls }] }
}
test('scorecard charges, extras and legal over boundaries', () => {
  let m = initial
  for (const delivery of [
    event(1, 0, 0, 'WIDE'),
    event(2, 0, 4, 'NO_BALL'),
    event(3, 1, 0, 'LEG_BYE', 2),
  ]) {
    m = advance(m, delivery)
  }
  assert.equal(m.batting[0].strikeRate, 200)
  assert.equal(m.bowling[0].conceded, 6)
  assert.equal(m.bowling[0].economy, 36)
  assert.equal(badge(m.history[1]), '5NB')
  assert.deepEqual(totals(timeline(m), 1), [{ runs: 8, wickets: 0, total: 8 }])
  assert.equal(overs(110), '18.2')
})
test('replay deduplicates, rejects gaps and resets at cycle boundaries', () => {
  const first = advance(initial, event(1, 1, 6))
  assert.equal(advance(first, event(1, 1, 6)), first)
  assert.throws(() => advance(first, event(3, 2, 2)))
  const chase = advance(first, event(2, 1, 0, 'NONE', 0, 1, 2, 'LBW'))
  assert.equal(chase.bowling[1].wickets, 1)
  assert.equal(timeline(chase)[0].label, '0.1')
  const fresh = advance(chase, event(3, 1, 1, 'NONE', 0, 2))
  assert.equal(fresh.batting[0].runs, 1)
  assert.equal(fresh.history.length, 1)
})
test('over chart groups a wide with the following legal ball', () => {
  let m = initial
  for (let i = 1; i <= 6; i++) m = advance(m, event(i, i, 1))
  m = advance(m, event(7, 6, 0, 'WIDE'))
  m = advance(m, event(8, 7, 4))
  assert.equal(timeline(m)[0].label, '1.1')
  assert.deepEqual(totals(timeline(m), 1)[1], { runs: 5, total: 11, wickets: 0 })
  assert.equal(m.lastSix.length, 6)
})
