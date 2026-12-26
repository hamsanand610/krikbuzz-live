export interface Delivery {
  type: 'ball'
  seq: number
  matchId: string
  recordedAt: number
  ball: {
    seq: number
    cycle: number
    innings: number
    striker: string
    nonStriker: string
    bowler: string
    runs: number
    legal: boolean
    outcome: { bat: number; extra: string; additional: number; dismissal: string | null }
  }
  innings: Array<{
    innings: number
    legalBalls: number
    currentRate: number | null
    requiredRate: number | null
    striker: string | null
    nonStriker: string | null
    bowler: string | null
    freeHit: boolean
    complete: boolean
    team: string
    runs: number
    wickets: number
    overs: string
    remainingBalls: number
    remainingRuns: number | null
    target: number | null
  }>
  result: {
    state: string
    winner: string | null
    marginRuns: number | null
    marginWickets: number | null
  }
}

export interface ChatEvent {
  type: 'chat'
  id: string
  matchId: string
  name: string
  text: string
  createdAt: number
}

export interface CommentaryEvent {
  type: 'commentary'
  matchId: string
  seq: number
  text: string
  provider: string
}

export interface SummaryEvent {
  type: 'summary'
  matchId: string
  cycle: number
  innings: number
  teamName: string
  score: string
  overs: string
  status: string
  provider: string
  narrative: string | null
  highlights: Array<{ kind: string; title: string; detail: string }>
}

type Status = 'connecting' | 'recovering' | 'live' | 'retrying' | 'closed'
interface Recovery {
  since: number
  through: number
  runs: number
  wickets: number
  balls: number
}
interface Options {
  matchId: string
  since: number
  onBall: (delivery: Delivery) => void
  onChat?: (message: ChatEvent) => void
  onCommentary?: (commentary: CommentaryEvent) => void
  onSummary?: (summary: SummaryEvent) => void
  onStatus: (status: Status) => void
  onRecovered?: (summary: Recovery) => void
  open?: (path: string) => WebSocket
}

// Supply the cursor belonging to the rendered snapshot. Apply each update synchronously.
export function matchStream(options: Options) {
  const { matchId, since, onBall, onStatus, onRecovered } = options
  if (!/^[\w-]{1,64}$/.test(matchId) || !Number.isSafeInteger(since) || since < 0) {
    throw new RangeError('Invalid match subscription')
  }
  let cursor = since
  let retries = 0
  let socket: WebSocket | undefined
  let timer: ReturnType<typeof setTimeout>
  let stopped = false
  let live = false
  const summary = (): Recovery => ({ since: cursor, through: cursor, runs: 0, wickets: 0, balls: 0 })
  let missed = summary()

  function retry() {
    if (stopped) return
    clearTimeout(timer)
    const previous = socket
    socket = undefined
    previous?.close()
    if (live) missed = summary()
    live = false
    const cap = Math.min(30000, 500 * 2 ** Math.min(retries++, 6))
    timer = setTimeout(connect, cap * (0.5 + Math.random() / 2))
    onStatus('retrying')
  }

  function connect() {
    if (stopped) return
    onStatus('connecting')
    const path = '/ws?matchId=' + matchId + '&since=' + cursor
    let ws: WebSocket
    try {
      ws = options.open ? options.open(path) : new WebSocket(path)
    } catch {
      retry()
      return
    }
    socket = ws
    timer = setTimeout(retry, 15000)
    ws.onopen = () => {
      if (socket === ws) onStatus('recovering')
    }
    ws.onclose = ws.onerror = () => {
      if (socket === ws) retry()
    }
    ws.onmessage = (event) => {
      if (ws !== socket) return
      clearTimeout(timer)
      timer = setTimeout(retry, 20000)
      try {
        const data = JSON.parse(event.data)
        if (data.type === 'ready' && data.seq === cursor) {
          live = true
          retries = 0
          onStatus('live')
          if (missed.balls) onRecovered?.({ ...missed })
          missed = summary()
          return
        }
        if (data.type === 'chat' && data.matchId === matchId) {
          options.onChat?.(data as ChatEvent)
          return
        }
        if (data.type === 'commentary' && data.matchId === matchId) {
          options.onCommentary?.(data as CommentaryEvent)
          return
        }
        if (data.type === 'summary' && data.matchId === matchId) {
          options.onSummary?.(data as SummaryEvent)
          return
        }
        if (
          data.type !== 'ball' ||
          data.matchId !== matchId ||
          !Number.isSafeInteger(data.seq) ||
          data.ball?.seq !== data.seq ||
          !Array.isArray(data.innings)
        )
          return retry()
        if (data.seq <= cursor) return
        if (data.seq !== cursor + 1) return retry()
        onBall(data)
        cursor = data.seq
        if (!live) {
          missed.through = cursor
          missed.balls++
          missed.runs += data.ball.runs
          if (data.ball.outcome.dismissal) missed.wickets++
        }
      } catch {
        retry()
      }
    }
  }
  connect()
  return {
    get lastSeq() {
      return cursor
    },
    close() {
      stopped = true
      clearTimeout(timer)
      const previous = socket
      socket = undefined
      previous?.close()
      onStatus('closed')
    },
  }
}
