import type { Delivery } from '../../shared/api/matchStream'
export type Ball = Delivery['ball']
export type Player = { id: string; name: string; role: string }
export type Team = { id: string; name: string; players: Player[] }
type Bat = {
  innings: number
  player: string
  runs: number
  balls: number
  fours: number
  sixes: number
  strikeRate: number | null
}
type Bowl = {
  innings: number
  player: string
  conceded: number
  balls: number
  wickets: number
  economy: number | null
}
export type Match = Pick<Delivery, 'innings' | 'result'> & {
  id: string
  cycle: number
  overs: number
  lastSeq: number
  teams: Team[]
  batting: Bat[]
  bowling: Bowl[]
  lastSix: Ball[]
  history: Ball[]
}
export const current = (m: Match) => m.innings[m.innings.length - 1]!
export const overs = (balls: number) => Math.floor(balls / 6) + '.' + (balls % 6)
export const short = (name: string) =>
  name
    .split(' ')
    .map((word) => word[0])
    .join('')
export const plural = (n: number, one: string, many = one + 's') => n + ' ' + (n === 1 ? one : many)
export const rate = (n: number | null | undefined) => n?.toFixed(2) ?? '–'
export const player = (m: Match, id: string | null) =>
  m.teams.flatMap((t) => t.players).find((p) => p.id === id)
export const tone = (b: Ball) =>
  b.outcome.dismissal ? 'wicket' : b.outcome.bat === 6 ? 'six' : b.outcome.bat === 4 ? 'four' : ''
export const extra = (b: Ball) =>
  b.outcome.extra
    .replace('NO_BALL', 'NB')
    .replace('LEG_BYE', 'LB')
    .replace('BYE', 'B')
    .replace('WIDE', 'WD')
    .replace('_', '+')
export const badge = (b: Ball) =>
  b.outcome.dismissal
    ? 'W'
    : b.outcome.extra === 'NONE'
      ? String(b.runs || '•')
      : (b.runs > 1 ? b.runs : '') + extra(b)
export function describe(m: Match, b: Ball) {
  const who = player(m, b.striker)?.name ?? 'Batter'
  const bowler = player(m, b.bowler)?.name ?? 'Bowler'
  const { dismissal, extra: kind, bat, additional } = b.outcome
  if (dismissal) return 'OUT! ' + who + ' · ' + dismissal.toLowerCase() + ' off ' + bowler
  if (kind !== 'NONE')
    return (
      kind.toLowerCase().replaceAll('_', ' ') +
      ' · ' +
      plural(b.runs, 'run') +
      ' added' +
      (bat ? ' (' + bat + ' off bat)' : additional ? ' (' + additional + ' additional)' : '')
    )
  return !bat
    ? 'No run · tight dot ball from ' + bowler
    : bat === 6
      ? 'SIX! ' + who + ' launches ' + bowler + ' for 6 runs'
      : bat === 4
        ? 'FOUR! ' + who + ' finds the rope for 4 runs'
        : bat === 1
          ? 'Single · ' + who + ' rotates the strike'
          : plural(bat, 'run') + ' · ' + who + ' runs hard'
}
export function advance(m: Match, d: Delivery): Match {
  if (d.seq <= m.lastSeq) return m
  if (d.seq !== m.lastSeq + 1) throw new Error('Sequence gap')
  const b = d.ball,
    same = b.cycle === m.cycle
  const batting = same ? [...m.batting] : [],
    bowling = same ? [...m.bowling] : []
  const find = (p: { player: string; innings: number }, id: string) =>
    p.player === id && p.innings === b.innings
  const ai = batting.findIndex((p) => find(p, b.striker)),
    bi = bowling.findIndex((p) => find(p, b.bowler))
  const a = {
    ...(batting[ai] ?? {
      player: b.striker,
      innings: b.innings,
      runs: 0,
      balls: 0,
      fours: 0,
      sixes: 0,
      strikeRate: null,
    }),
  }
  const o = {
    ...(bowling[bi] ?? {
      player: b.bowler,
      innings: b.innings,
      balls: 0,
      conceded: 0,
      wickets: 0,
      economy: null,
    }),
  }
  a.runs += b.outcome.bat
  if (b.outcome.extra !== 'WIDE') a.balls++
  if (b.outcome.bat === 4) a.fours++
  if (b.outcome.bat === 6) a.sixes++
  a.strikeRate = a.balls ? (100 * a.runs) / a.balls : null
  o.balls += Number(b.legal)
  o.conceded += b.outcome.extra === 'WIDE' ? b.runs : b.outcome.bat + Number(!b.legal)
  o.wickets += Number(!!b.outcome.dismissal)
  o.economy = o.balls ? (6 * o.conceded) / o.balls : null
  batting[ai < 0 ? batting.length : ai] = a
  bowling[bi < 0 ? bowling.length : bi] = o
  const history = [...(same ? m.history : []), b].slice(-384)
  return {
    ...m,
    history,
    lastSix: history.slice(-6),
    cycle: b.cycle,
    lastSeq: b.seq,
    innings: d.innings,
    result: d.result,
    batting,
    bowling,
  }
}

export function timeline(m: Match) {
  const counts = m.innings.map((i) => i.legalBalls)
  return [...m.history].reverse().map((b) => {
    const i = b.innings - 1
    const prior = counts[i]! - Number(b.legal)
    counts[i] = prior
    return {
      ...b,
      over: Math.floor(prior / 6) + 1,
      label: Math.floor(prior / 6) + '.' + ((prior % 6) + 1),
    }
  })
}
export function fallOfWickets(m: Match, innings: number) {
  const balls = timeline(m).filter((b) => b.innings === innings).reverse()
  const fow: { wicket: number; score: number; batter: string; over: string }[] = []
  let score = 0
  for (const b of balls) {
    score += b.runs
    if (b.outcome.dismissal) {
      fow.push({
        wicket: fow.length + 1,
        score,
        batter: player(m, b.striker)?.name ?? 'Batter',
        over: b.label,
      })
    }
  }
  return fow
}
export function totals(balls: ReturnType<typeof timeline>, innings: number) {
  const rows: { runs: number; total: number; wickets: number }[] = []
  let total = 0
  for (const b of [...balls].reverse())
    if (b.innings === innings) {
      const row = (rows[b.over - 1] ??= { runs: 0, total: 0, wickets: 0 })
      row.runs += b.runs
      row.total = total += b.runs
      if (b.outcome.dismissal) row.wickets++
    }
  return rows
}
