import type { SummaryEvent } from '../../shared/api/matchStream'
import type { Match } from '../match/model'
import type { CommentaryMap } from '../match/useMatch'

const DB_NAME = 'krikbuzz-offline'
const DB_VERSION = 1
const STORE = 'snapshots'
const MAX_HISTORY = 120
const MAX_COMMENTARY = 60

export type CachedSnapshot = {
  matchId: string
  cycle: number
  lastSeq: number
  syncedAt: number
  match: Match
  commentary: CommentaryMap
  summaries?: SummaryEvent[]
}

export function shouldReplaceSnapshot(existing: CachedSnapshot | undefined, nextCycle: number, nextSeq: number): boolean {
  if (!existing) return true
  if (nextCycle > existing.cycle) return true
  if (nextCycle < existing.cycle) return false
  return nextSeq >= existing.lastSeq
}

export function buildSafeSnapshot(
  match: Match,
  commentary: CommentaryMap,
  syncedAt = Date.now(),
  summaries: SummaryEvent[] = [],
): CachedSnapshot {
  // Store ONLY public match scorecard data and bounded commentary — never auth tokens, chat, or predictions.
  const entries = Object.entries(commentary)
    .sort((a, b) => Number(b[0]) - Number(a[0]))
    .slice(0, MAX_COMMENTARY)
  const boundedCommentary: CommentaryMap = {}
  for (const [k, v] of entries) {
    boundedCommentary[Number(k)] = { text: v.text, provider: v.provider }
  }
  const safeMatch: Match = {
    ...match,
    history: match.history.slice(-MAX_HISTORY),
    lastSix: match.lastSix.slice(-6),
  }
  return {
    matchId: match.id,
    cycle: match.cycle,
    lastSeq: match.lastSeq,
    syncedAt,
    match: safeMatch,
    commentary: boundedCommentary,
    // Keep only completed summaries matching the active cycle (prevents stale summaries on cycle rollover).
    summaries: summaries.filter((s) => s.cycle === match.cycle).slice(0, 2),
  }
}

export function formatRelativeAge(syncedAt: number, now = Date.now()): string {
  const diffSec = Math.max(0, Math.floor((now - syncedAt) / 1000))
  if (diffSec < 15) return 'just now'
  if (diffSec < 60) return diffSec + 's ago'
  const mins = Math.floor(diffSec / 60)
  if (mins === 1) return '1 minute ago'
  if (mins < 60) return mins + ' minutes ago'
  const hrs = Math.floor(mins / 60)
  return hrs === 1 ? '1 hour ago' : hrs + ' hours ago'
}

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    if (typeof indexedDB === 'undefined') {
      reject(new Error('IndexedDB unavailable'))
      return
    }
    const req = indexedDB.open(DB_NAME, DB_VERSION)
    req.onupgradeneeded = () => {
      const db = req.result
      if (!db.objectStoreNames.contains(STORE)) {
        db.createObjectStore(STORE, { keyPath: 'matchId' })
      }
    }
    req.onsuccess = () => resolve(req.result)
    req.onerror = () => reject(req.error || new Error('IndexedDB open failed'))
  })
}

export async function loadCachedSnapshot(matchId: string): Promise<CachedSnapshot | undefined> {
  try {
    const db = await openDb()
    return await new Promise<CachedSnapshot | undefined>((resolve, reject) => {
      const tx = db.transaction(STORE, 'readonly')
      const req = tx.objectStore(STORE).get(matchId)
      req.onsuccess = () => resolve(req.result as CachedSnapshot | undefined)
      req.onerror = () => reject(req.error)
    })
  } catch {
    return undefined
  }
}

export async function saveCachedSnapshot(
  match: Match,
  commentary: CommentaryMap,
  summaries: SummaryEvent[] = [],
): Promise<void> {
  try {
    const db = await openDb()
    // Single readwrite transaction guarantees atomic stale-snapshot comparison and replacement.
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(STORE, 'readwrite')
      const store = tx.objectStore(STORE)
      const getReq = store.get(match.id)
      getReq.onsuccess = () => {
        const existing = getReq.result as CachedSnapshot | undefined
        if (!shouldReplaceSnapshot(existing, match.cycle, match.lastSeq)) return
        const next = buildSafeSnapshot(match, commentary, Date.now(), summaries)
        store.put(next)
      }
      tx.oncomplete = () => resolve()
      tx.onerror = () => reject(tx.error || new Error('IndexedDB write failed'))
      tx.onabort = () => reject(tx.error || new Error('IndexedDB transaction aborted'))
    })
  } catch {
    /* Never break live scoring if storage quota or private mode blocks IndexedDB. */
  }
}
