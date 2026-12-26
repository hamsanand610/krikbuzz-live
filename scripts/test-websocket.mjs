// Read-only localhost probe. Use only against an idle development server.
import assert from 'node:assert/strict'
import { setTimeout as delay } from 'node:timers/promises'

const port = Number(process.argv[2] ?? 8080)
const host = '127.0.0.1:' + port
const snapshot = async () => (await (await fetch('http://' + host + '/api/matches')).json())
  .find(match => match.id === 'demo').lastSeq
const start = await snapshot()
const fans = []
const wait = async condition => {
  const deadline = Date.now() + 45000
  while (!condition()) {
    assert.ok(Date.now() < deadline, 'WebSocket deadline exceeded')
    await delay(25)
  }
}

try {
  for (let i = 0; i < 50; i++) {
    const socket = new WebSocket('ws://' + host + '/ws?matchId=demo&since=' + start)
    const fan = { socket, ready: false, seq: [], delays: [] }
    fans.push(fan)
    socket.onmessage = ({ data }) => {
      const now = Date.now()
      const message = JSON.parse(data)
      if (message.type === 'chat' || message.type === 'commentary' || message.type === 'summary') return
      if (message.type === 'ready') fan.ready = true
      else {
        assert.equal(message.type, 'ball')
        assert.equal(message.seq, start + fan.seq.length + 1)
        assert.equal(message.ball.seq, message.seq)
        assert.ok(message.innings.length)
        fan.seq.push(message.seq)
        fan.delays.push(now - message.recordedAt)
      }
    }
  }
  await wait(() => fans.every(f => f.ready))
  const offset = (await snapshot()) - start
  await wait(() => fans.every(f => f.seq.length >= offset + 10))
  const times = fans.flatMap(f => f.delays.slice(offset, offset + 10)).sort((a,b) => a-b)
  assert.equal(times.length, 500)
  console.log({ clients: 50, samples: times.length, p95: times[474], p99: times[494], max: times.at(-1) })
  assert.ok(times.at(-1) < 1000)
} finally {
  for (const fan of fans) fan.socket.close()
}
