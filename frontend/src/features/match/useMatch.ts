import { useEffect, useState } from 'react'
import { base } from '../../shared/api/config'
import { matchStream, type ChatEvent, type CommentaryEvent, type SummaryEvent } from '../../shared/api/matchStream'
import { mergeChat } from '../chat/history'
import { loadCachedSnapshot, saveCachedSnapshot } from '../offline/scorecardCache'
import { advance, plural, type Ball, type Match } from './model'

export type CommentaryMap = Record<number, { text: string; provider: string }>

export function useMatch() {
  const [match, setMatch] = useState<Match>()
  const [chat, setChat] = useState<ChatEvent[]>([])
  const [commentary, setCommentary] = useState<CommentaryMap>({})
  const [summaries, setSummaries] = useState<SummaryEvent[]>([])
  const [status, setStatus] = useState('connecting')
  const [notice, setNotice] = useState('')
  const [motion, setMotion] = useState(0)
  const [retry, setRetry] = useState(0)
  const [syncedAt, setSyncedAt] = useState<number | undefined>()
  const [browserOffline, setBrowserOffline] = useState(
    () => typeof navigator !== 'undefined' && !navigator.onLine,
  )

  useEffect(() => {
    const onOffline = () => setBrowserOffline(true)
    const onOnline = () => {
      setBrowserOffline(false)
      setRetry((n) => n + 1)
    }
    window.addEventListener('offline', onOffline)
    window.addEventListener('online', onOnline)
    return () => {
      window.removeEventListener('offline', onOffline)
      window.removeEventListener('online', onOnline)
    }
  }, [])
  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller
    let stream: ReturnType<typeof matchStream> | undefined
    let live = false,
      connected = false,
      syncing = false
    let state: Match
    let commState: CommentaryMap = {}
    let summaryState: SummaryEvent[] = []
    function upsertSummary(next: SummaryEvent) {
      summaryState = [
        ...summaryState.filter((s) => !(s.cycle === next.cycle && s.innings === next.innings)),
        next,
      ].sort((a, b) => a.innings - b.innings)
      setSummaries(summaryState)
      if (state) void saveCachedSnapshot(state, commState, summaryState)
    }
    async function get(path: string) {
      const response = await fetch(base + path, { signal, cache: 'no-store', redirect: 'error' })
      if (!response.ok) throw new Error('Match unavailable')
      return response.json()
    }
    async function snapshot(): Promise<Match> {
      const found = ((await get('/matches')) as Match[]).find((m) => m.id === 'demo')
      if (!found) throw new Error('Demo unavailable')
      return found
    }
    async function reconcile() {
      if (syncing) return
      syncing = true
      try {
        const next = await snapshot()
        if (!signal.aborted && next.lastSeq === state.lastSeq) {
          state = { ...next, history: state.history }
          setMatch(state)
        }
      } catch {
        /* Keep the verified stream projection until the next over. */
      } finally {
        syncing = false
      }
    }
    async function syncChat() {
      try {
        const { messages } = (await get('/matches/demo/chat')) as { messages: ChatEvent[] }
        if (!signal.aborted) setChat((prev) => mergeChat(prev, messages))
      } catch {
        /* Retain received messages until the next connection. */
      }
    }
    async function start() {
      setStatus('connecting')
      const cached = await loadCachedSnapshot('demo')
      if (cached && !signal.aborted) {
        state = cached.match
        commState = cached.commentary
        summaryState = (cached.summaries || []).filter((s) => s.cycle === cached.match.cycle)
        setMatch(cached.match)
        setCommentary(cached.commentary)
        setSummaries(summaryState)
        setSyncedAt(cached.syncedAt)
      }
      const first = await snapshot()
      if (signal.aborted) return
      state = { ...first, history: first.lastSix }
      setMatch(state)
      const nowTs = Date.now()
      setSyncedAt(nowTs)
      void saveCachedSnapshot(state, commState, summaryState)
      stream = matchStream({
        matchId: first.id,
        since: first.lastSeq,
        onStatus(value) {
          if (signal.aborted) return
          live = value === 'live'
          setStatus(value)
          if (live) {
            void syncChat()
            if (connected) void reconcile()
            queueMicrotask(() => {
              connected = true
            })
          }
        },
        onBall(d) {
          if (signal.aborted) return
          state = advance(state, d)
          setMatch(state)
          setSyncedAt(Date.now())
          void saveCachedSnapshot(state, commState, summaryState)
          if (live) {
            setMotion(d.seq)
            if (d.ball.legal && d.innings[d.ball.innings - 1]!.legalBalls % 6 === 0) void reconcile()
          }
        },
        onChat(msg) {
          if (signal.aborted) return
          setChat((prev) => mergeChat(prev, [msg]))
        },
        onCommentary(item: CommentaryEvent) {
          if (signal.aborted) return
          commState = { ...commState, [item.seq]: { text: item.text, provider: item.provider } }
          setCommentary((prev) =>
            prev[item.seq]?.text === item.text
              ? prev
              : { ...prev, [item.seq]: { text: item.text, provider: item.provider } },
          )
        },
        onSummary(item: SummaryEvent) {
          if (signal.aborted) return
          upsertSummary(item)
          if (live && item.cycle === state.cycle) {
            setNotice('AI innings summary ready · Innings ' + item.innings)
          }
        },
        onRecovered(summary) {
          if (connected)
            setNotice(
              'Back online · ' +
                plural(summary.balls, 'delivery', 'deliveries') +
                ' missed · ' +
                plural(summary.runs, 'run') +
                ' · ' +
                plural(summary.wickets, 'wicket'),
            )
        },
      })
      // The socket may advance during this fetch. Merge only history at or before the original cursor.
      const recent = (await get('/matches/demo/balls?since=' + Math.max(0, first.lastSeq - 384))) as {
        balls: Ball[]
      }
      if (signal.aborted || state.cycle !== first.cycle) return
      const prior = recent.balls.filter((b) => b.cycle === state.cycle && b.seq <= first.lastSeq)
      state = {
        ...state,
        history: [...prior, ...state.history.filter((b) => b.seq > first.lastSeq)].slice(-384),
      }
      setMatch(state)
      try {
        const commRes = (await get(
          '/matches/demo/commentary?since=' + Math.max(0, first.lastSeq - 384),
        )) as { commentary: Array<{ seq: number; text: string; provider: string }> }
        if (!signal.aborted) {
          const next: CommentaryMap = {}
          for (const item of commRes.commentary) {
            next[item.seq] = { text: item.text, provider: item.provider }
          }
          commState = { ...next, ...commState }
          setCommentary((prev) => ({ ...next, ...prev }))
          void saveCachedSnapshot(state, commState, summaryState)
        }
      } catch {
        /* Commentary is non-blocking; feed remains available if AI is offline. */
      }
      try {
        const sumRes = (await get('/matches/demo/summaries?cycle=' + first.cycle)) as {
          summaries: SummaryEvent[]
        }
        if (!signal.aborted && Array.isArray(sumRes.summaries)) {
          summaryState = sumRes.summaries
          setSummaries(summaryState)
          void saveCachedSnapshot(state, commState, summaryState)
        }
      } catch {
        /* Summary loading is non-blocking. */
      }
    }
    void start().catch(() => {
      if (!signal.aborted) {
        if (!stream) setStatus(typeof navigator !== 'undefined' && !navigator.onLine ? 'offline' : 'unavailable')
        else setNotice('Earlier deliveries unavailable. Live updates continue.')
      }
    })
    return () => {
      controller.abort()
      stream?.close()
    }
  }, [retry])
  const effectiveStatus = browserOffline ? 'offline' : status
  return {
    match,
    chat,
    commentary,
    summaries,
    status: effectiveStatus,
    syncedAt,
    notice,
    motion,
    dismiss: () => setNotice(''),
    retry: () => setRetry((n) => n + 1),
  }
}
