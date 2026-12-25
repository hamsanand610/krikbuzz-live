import test from 'node:test'
import assert from 'node:assert/strict'
import { matchStream } from './matchStream.ts'

test('resume only applied balls, ignore duplicates, recover gaps and report status', async () => {
  const sockets = [], applied = [], recovered = [], statuses = []
  const stream = matchStream({
    matchId: 'demo', since: 5,
    onStatus: status => statuses.push(status),
    onBall: row => applied.push(row.seq),
    onRecovered: summary => recovered.push(summary),
    open(path) {
      const socket = { path, close() {}, emit(row) { this.onmessage({ data: JSON.stringify(row) }) } }
      sockets.push(socket)
      return socket
    },
  })
  const ball = seq => ({ type: 'ball', seq, matchId: 'demo', innings: [],
    ball: { seq, runs: 2, outcome: { dismissal: null } } })
  try {
    const first = sockets[0]
    first.onopen()
    first.emit(ball(6))
    first.emit(ball(6))
    first.emit(ball(8))
    assert.equal(stream.lastSeq, 6)
    assert.equal(statuses.at(-1), 'retrying')
    await new Promise(resolve => setTimeout(resolve, 550))
    const next = sockets[1]
    assert.equal(next.path, '/ws?matchId=demo&since=6')
    first.emit(ball(7))
    next.onopen()
    next.emit(ball(7))
    next.emit({ type: 'ready', seq: 7 })
    next.emit(ball(8))
    assert.deepEqual(applied, [6, 7, 8])
    assert.equal(statuses.at(-1), 'live')
    assert.deepEqual(recovered, [{ since: 5, through: 7, balls: 2, runs: 4, wickets: 0 }])
  } finally { stream.close() }
  assert.equal(statuses.at(-1), 'closed')
})

test('failed rendering preserves previous cursor', () => {
  const socket = { close() {} }
  const stream = matchStream({ matchId: 'demo', since: 0, open: () => socket,
    onBall() { throw new Error('render failed') }, onStatus() {} })
  socket.onmessage({ data: JSON.stringify({ type: 'ball', matchId: 'demo', seq: 1,
    ball: { seq: 1 }, innings: [] }) })
  assert.equal(stream.lastSeq, 0)
  stream.close()
})
