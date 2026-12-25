import { useState } from 'react'
import { current, describe, overs, player, rate, short, timeline, totals, type Match } from './model'
import { Chip, Crest } from './Scoreboard'

export function Detail({ m, id }: { m: Match; id: string | number }) {
  if (typeof id === 'number') {
    const b = timeline(m).find((b) => b.seq === id)
    return b ? (
      <>
        <h2>
          Innings {b.innings} · {b.label}
        </h2>
        <p>
          <Chip ball={b} /> {describe(m, b)}
        </p>
        <p>
          {player(m, b.bowler)?.name} to {player(m, b.striker)?.name}
        </p>
        <p>
          {b.outcome.bat} off the bat · {b.runs - b.outcome.bat} extras
        </p>
      </>
    ) : (
      <p>Delivery outside the current match.</p>
    )
  }
  const p = player(m, id)!,
    t = m.teams.find((t) => t.players.includes(p))!
  const a = m.batting.find((x) => x.player === id),
    o = m.bowling.find((x) => x.player === id)
  return (
    <>
      <Crest id={t.id} />
      <h2>{p.name}</h2>
      <p>
        {t.name} · {p.role.toLowerCase().replace('_', ' ')}
      </p>
      <h3>Batting</h3>
      <p>
        {a
          ? a.runs +
            ' runs from ' +
            a.balls +
            ' balls · ' +
            a.fours +
            ' fours · ' +
            a.sixes +
            ' sixes · SR ' +
            rate(a.strikeRate)
          : 'Yet to face a ball'}
      </p>
      <h3>Bowling</h3>
      <p>
        {o
          ? o.wickets +
            ' wickets · ' +
            o.conceded +
            ' runs · ' +
            overs(o.balls) +
            ' overs · Eco ' +
            rate(o.economy)
          : 'Yet to bowl'}
      </p>
    </>
  )
}

export function Scorecard({ m, profile }: { m: Match; profile: (id: string) => void }) {
  const [index, setIndex] = useState<number>()
  const f = m.innings[index ?? m.innings.length - 1]!
  const team = m.teams.find((t) => t.id === f.team)!
  const bowling = m.bowling.filter((b) => b.innings === f.innings)
  const bat = m.batting.filter((b) => b.innings === f.innings)
  return (
    <section className="panel card">
      <div className="panelTitle">
        <h2>Scorecard</h2>
        <div className="switch">
          {m.innings.map((i, n) => (
            <button key={n} aria-pressed={f === i} onClick={() => setIndex(n)}>
              {short(m.teams[n]!.name)} {i.runs}/{i.wickets}
            </button>
          ))}
        </div>
      </div>
      <h3>
        {team.name} · {f.overs} overs
      </h3>
      <div className="scroll" tabIndex={0}>
        <table>
          <thead>
            <tr>
              {['Batter', 'R', 'B', '4s', '6s', 'SR'].map((v) => (
                <th key={v}>{v}</th>
              ))}
            </tr>
          </thead>
          <tbody>
            {team.players.map((p) => {
              const a = bat.find((v) => v.player === p.id)
              const out = m.history.find((b) => b.striker === p.id && b.outcome.dismissal)
              const active = p.id === f.striker || p.id === f.nonStriker
              const seen =
                m.history.filter((b) => b.innings === f.innings && b.outcome.dismissal).length ===
                f.wickets
              return (
                <tr key={p.id}>
                  <td>
                    <button onClick={() => profile(p.id)}>
                      {p.name}
                      {p.id === f.striker ? ' *' : ''}
                    </button>
                    <small>
                      {out
                        ? out.outcome.dismissal?.toLowerCase() + ' · ' + player(m, out.bowler)?.name
                        : active
                          ? 'Batting'
                          : !seen
                            ? 'Dismissal details unavailable'
                            : !a
                              ? f.complete
                                ? 'Did not bat'
                                : 'Yet to bat'
                              : 'Not out'}
                    </small>
                  </td>
                  {[a?.runs, a?.balls, a?.fours, a?.sixes, rate(a?.strikeRate)].map((v, i) => (
                    <td key={i}>{v ?? (active ? 0 : '–')}</td>
                  ))}
                </tr>
              )
            })}
          </tbody>
        </table>
      </div>
      <p>
        Extras <b>{f.runs - bat.reduce((n, a) => n + a.runs, 0)}</b> · Total{' '}
        <b>
          {f.runs}/{f.wickets}
        </b>
      </p>
      <div className="scroll" tabIndex={0}>
        <table>
          <thead>
            <tr>
              {['Bowler', 'Ov', 'R', 'W', 'Eco'].map((v) => (
                <th key={v}>{v}</th>
              ))}
            </tr>
          </thead>
          <tbody>
            {bowling.map((o) => (
              <tr key={o.player}>
                <td>
                  <button onClick={() => profile(o.player)}>{player(m, o.player)?.name}</button>
                </td>
                <td>{overs(o.balls)}</td>
                <td>{o.conceded}</td>
                <td>{o.wickets}</td>
                <td>{rate(o.economy)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  )
}

export function Insights({ m }: { m: Match }) {
  const [over, setOver] = useState<number>()
  const [bars, setBars] = useState(false)
  const balls = timeline(m)
  const series = m.innings.map((i) => totals(balls, i.innings))
  const value = bars ? 'runs' : 'total'
  const max = Math.max(10, Math.ceil(Math.max(0, ...series.flat().map((r) => r[value])) / 10) * 10)
  const f = current(m),
    recent = balls.filter((b) => b.innings === f.innings)
  const selected = over ?? Math.max(0, series.at(-1)!.length - 1)
  const lastOut = recent.findIndex((b) => b.outcome.dismissal)
  const stand = recent.slice(0, lastOut === -1 ? recent.length : lastOut)
  const full =
    balls.filter((b) => b.legal).length === m.innings.reduce((n, i) => n + i.legalBalls, 0) &&
    balls.reduce((n, b) => n + b.runs, 0) === m.innings.reduce((n, i) => n + i.runs, 0)
  return (
    <section className="panel chart">
      <div className="panelTitle">
        <h2>Run comparison</h2>
        <div className="switch">
          {['Progression', 'Per over'].map((s, i) => (
            <button key={s} aria-pressed={bars === !!i} onClick={() => setBars(!!i)}>
              {s}
            </button>
          ))}
        </div>
      </div>
      {!full || !balls.length ? (
        <p>
          {balls.length ? 'Waiting for complete innings history.' : 'Waiting for the first delivery.'}
        </p>
      ) : (
        <>
          <div className="plot">
            <svg
              viewBox="0 0 500 210"
              role="img"
              aria-label="Runs by over. Select an over below for exact totals and wickets."
            >
              {[0, 0.5, 1].map((v) => (
                <g key={v}>
                  <text x="0" y={189 - 170 * v}>
                    {v * max}
                  </text>
                  <path d={'M38 ' + (185 - 170 * v) + 'H500'} stroke="var(--border)" />
                </g>
              ))}
              {series.map((rows, n) => (
                <g key={n} fill={n ? 'var(--orangeText)' : 'var(--green)'}>
                  {!bars && (
                    <polyline
                      points={
                        '38,185 ' +
                        rows.map((r, i) => 50 + i * 23 + ',' + (185 - (170 * r.total) / max)).join(' ')
                      }
                      stroke={n ? 'var(--orangeText)' : 'var(--green)'}
                      fill="none"
                      strokeWidth="3"
                    />
                  )}
                  {rows.map((r, i) => {
                    const x = 50 + i * 23,
                      y = 185 - (170 * r[value]) / max
                    return (
                      <g key={i}>
                        {bars ? (
                          <rect x={x - 8 + n * 9} y={y} width="8" height={185 - y} />
                        ) : (
                          <circle cx={x} cy={y} r="3" />
                        )}
                        {r.wickets > 0 && (
                          <circle cx={x + (bars ? n * 9 - 4 : 0)} cy={y - 6} r="4" fill="var(--red)" />
                        )}
                      </g>
                    )
                  })}
                </g>
              ))}
            </svg>
            <div>
              {Array.from({ length: m.overs }, (_, i) => (
                <button
                  key={i}
                  disabled={!series[0]?.[i] && !series[1]?.[i]}
                  onFocus={() => setOver(i)}
                  onPointerEnter={() => setOver(i)}
                  onClick={() => setOver(i)}
                  aria-pressed={selected === i}
                  aria-label={'Over ' + (i + 1)}
                >
                  {i + 1}
                </button>
              ))}
            </div>
          </div>
          <p>
            Over {selected + 1} · <span className="out">● Wicket</span>
          </p>
          {series.map((rows, i) => (
            <p key={i}>
              <b className={i ? 'orange' : 'green'}>{m.teams[i]!.name}</b> ·{' '}
              {rows[selected]
                ? rows[selected]![value] + ' runs · ' + rows[selected]!.wickets + ' wickets this over'
                : '–'}
            </p>
          ))}
          <h3>Current innings</h3>
          <p>
            {recent.filter((b) => b.outcome.bat >= 4).length} boundaries ·{' '}
            {recent.filter((b) => !b.runs && !b.outcome.dismissal).length} dots
          </p>
          {!f.complete && (
            <p>
              Partnership · {stand.reduce((n, b) => n + b.runs, 0)} from{' '}
              {stand.filter((b) => b.legal).length} balls
            </p>
          )}
        </>
      )}
    </section>
  )
}
