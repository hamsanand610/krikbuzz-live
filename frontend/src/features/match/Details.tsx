import { useState } from 'react'
import { WhiteBall3D } from './Icons'
import {
  current,
  describe,
  fallOfWickets,
  overs,
  player,
  plural,
  rate,
  short,
  timeline,
  totals,
  type Match,
} from './model'
import { Chip, Crest } from './Scoreboard'

export function Detail({ m, id }: { m: Match; id: string | number }) {
  if (typeof id === 'number') {
    const b = timeline(m).find((b) => b.seq === id)
    const extras = b ? b.runs - b.outcome.bat : 0
    return b ? (
      <div className="detail-card">
        <div className="detail-head">
          <Chip ball={b} />
          <div>
            <span className="eyebrow">Innings {b.innings} · Over {b.label}</span>
            <h2>{describe(m, b)}</h2>
          </div>
        </div>
        <p className="detail-matchup">
          <strong>{player(m, b.bowler)?.name}</strong> to <strong>{player(m, b.striker)?.name}</strong>
        </p>
        <div className="stat-grid">
          <div className="stat-tile">
            <span>Total</span>
            <b>{plural(b.runs, 'run')}</b>
          </div>
          <div className="stat-tile">
            <span>Bat</span>
            <b>{plural(b.outcome.bat, 'run')}</b>
          </div>
          <div className="stat-tile">
            <span>Extras</span>
            <b>{plural(extras, 'run')}</b>
          </div>
        </div>
      </div>
    ) : (
      <p>Delivery outside the current match.</p>
    )
  }
  const p = player(m, id)!,
    t = m.teams.find((t) => t.players.includes(p))!
  const a = m.batting.find((x) => x.player === id),
    o = m.bowling.find((x) => x.player === id)
  const initials = short(p.name).slice(0, 2).toUpperCase()
  return (
    <div className="player-profile">
      <div className="profile-banner">
        <div className={'avatar ' + t.id} aria-hidden="true">
          {initials}
        </div>
        <div className="profile-id">
          <div className="profile-team">
            <Crest id={t.id} />
            <span>{t.name}</span>
          </div>
          <h2>{p.name}</h2>
          <span className="role-pill">{p.role.toLowerCase().replace('_', ' ')}</span>
        </div>
      </div>

      <div className="profile-section">
        <h3>Batting · Current match</h3>
        {a ? (
          <>
            <div className="stat-grid">
              <div className="stat-tile solid-dark">
                <span>Runs</span>
                <b>{a.runs}</b>
              </div>
              <div className="stat-tile accent">
                <span>Strike rate</span>
                <b>{rate(a.strikeRate)}</b>
              </div>
              <div className="stat-tile">
                <span>Balls</span>
                <b>{a.balls}</b>
              </div>
              <div className="stat-tile">
                <span>4s / 6s</span>
                <b>
                  {a.fours} / {a.sixes}
                </b>
              </div>
            </div>
            <p className="profile-note">
              {plural(a.runs, 'run')} from {plural(a.balls, 'ball')} ({plural(a.fours, 'four')},{' '}
              {plural(a.sixes, 'six', 'sixes')})
            </p>
          </>
        ) : (
          <p className="empty">Yet to face a ball in this innings.</p>
        )}
      </div>

      <div className="profile-section">
        <h3>Bowling · Current match</h3>
        {o ? (
          <>
            <div className="stat-grid">
              <div className="stat-tile solid-dark">
                <span>Wickets</span>
                <b>{o.wickets}</b>
              </div>
              <div className="stat-tile accent">
                <span>Economy</span>
                <b>{rate(o.economy)}</b>
              </div>
              <div className="stat-tile">
                <span>Overs</span>
                <b>{overs(o.balls)}</b>
              </div>
              <div className="stat-tile">
                <span>Conceded</span>
                <b>{o.conceded}</b>
              </div>
            </div>
            <p className="profile-note">
              {plural(o.wickets, 'wicket')} for {plural(o.conceded, 'run')} in {overs(o.balls)} overs
            </p>
          </>
        ) : (
          <p className="empty">Yet to bowl in this innings.</p>
        )}
      </div>
    </div>
  )
}

export function Scorecard({ m, profile }: { m: Match; profile: (id: string) => void }) {
  const [index, setIndex] = useState<number>()
  const f = m.innings[index ?? m.innings.length - 1]!
  const team = m.teams.find((t) => t.id === f.team)!
  const bowling = m.bowling.filter((b) => b.innings === f.innings)
  const bat = m.batting.filter((b) => b.innings === f.innings)
  const fow = fallOfWickets(m, f.innings)
  return (
    <section className="panel card">
      <div className="panelTitle">
        <div>
          <span className="eyebrow">Full innings</span>
          <h2>Scorecard</h2>
        </div>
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
              const onStrike = p.id === f.striker
              const seen =
                m.history.filter((b) => b.innings === f.innings && b.outcome.dismissal).length ===
                f.wickets
              return (
                <tr key={p.id} className={onStrike ? 'active-row' : undefined}>
                  <td>
                    <button onClick={() => profile(p.id)}>
                      {p.name}
                      {onStrike && <strong className="strike-dot"> *</strong>}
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
      <p className="card-total">
        Extras <b>{f.runs - bat.reduce((n, a) => n + a.runs, 0)}</b> · Total{' '}
        <b>
          {f.runs}/{f.wickets}
        </b>
      </p>
      {fow.length > 0 && (
        <div className="fow-box">
          <span className="eyebrow">Fall of wickets</span>
          <div className="fow-list">
            {fow.map((w) => (
              <span key={w.wicket} className="fow-chip">
                <b>
                  {w.wicket}-{w.score}
                </b>{' '}
                {w.batter} ({w.over})
              </span>
            ))}
          </div>
        </div>
      )}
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
  const boundaries = recent.filter((b) => b.outcome.bat >= 4).length
  const fours = recent.filter((b) => b.outcome.bat === 4).length
  const sixes = recent.filter((b) => b.outcome.bat === 6).length
  const onesToThrees = recent.filter((b) => b.outcome.bat >= 1 && b.outcome.bat <= 3).length
  const dots = recent.filter((b) => !b.runs && !b.outcome.dismissal).length
  return (
    <section className="panel chart">
      <div className="panelTitle">
        <div>
          <span className="eyebrow">Match analytics</span>
          <h2>Run comparison</h2>
        </div>
        <div className="switch">
          {['Progression', 'Per over'].map((s, i) => (
            <button key={s} aria-pressed={bars === !!i} onClick={() => setBars(!!i)}>
              {s}
            </button>
          ))}
        </div>
      </div>
      {!full || !balls.length ? (
        <p className="empty">
          {balls.length ? 'Waiting for complete innings history.' : 'Waiting for the first delivery.'}
        </p>
      ) : (
        <>
          <div className="chart-legend" aria-label="Chart legend">
            {m.innings.map((inn, i) => (
              <span key={inn.innings} className="legend-item">
                <i className={i ? 'dot chrome-bg' : 'dot crimson-bg'} aria-hidden="true" />
                {m.teams[i]!.name}
              </span>
            ))}
            <span className="legend-item">
              <WhiteBall3D size={14} />
              Wicket event
            </span>
          </div>

          <div className="plot">
            <svg
              viewBox="0 0 500 210"
              role="img"
              aria-label="Runs by over. Select an over below for exact totals and wickets."
            >
              <defs>
                <radialGradient id="whiteCricketBall" cx="35%" cy="30%" r="68%">
                  <stop offset="0%" stopColor="#ffffff" />
                  <stop offset="65%" stopColor="#e2e2e0" />
                  <stop offset="100%" stopColor="#8e8e92" />
                </radialGradient>
              </defs>
              {[0, 0.5, 1].map((v) => (
                <g key={v}>
                  <text x="0" y={189 - 170 * v}>
                    {v * max}
                  </text>
                  <path d={'M38 ' + (185 - 170 * v) + 'H500'} stroke="var(--border)" />
                </g>
              ))}
              <line
                x1={50 + selected * 23}
                y1="15"
                x2={50 + selected * 23}
                y2="185"
                stroke="var(--crimson)"
                strokeWidth="1.5"
                strokeDasharray="3 3"
                opacity="0.8"
              />
              {series.map((rows, n) => (
                <g key={n} fill={n ? 'var(--chromeText)' : 'var(--crimson)'}>
                  {!bars && (
                    <polyline
                      points={
                        '38,185 ' +
                        rows.map((r, i) => 50 + i * 23 + ',' + (185 - (170 * r.total) / max)).join(' ')
                      }
                      stroke={n ? 'var(--chromeText)' : 'var(--crimson)'}
                      fill="none"
                      strokeWidth="3"
                      strokeLinejoin="round"
                    />
                  )}
                  {rows.map((r, i) => {
                    const x = 50 + i * 23,
                      y = 185 - (170 * r[value]) / max
                    const isSelected = i === selected
                    return (
                      <g key={i}>
                        {bars ? (
                          <rect
                            x={x - 8 + n * 9}
                            y={y}
                            width="8"
                            height={Math.max(2, 185 - y)}
                            rx="2"
                            opacity={isSelected ? 1 : 0.72}
                          />
                        ) : (
                          <circle
                            cx={x}
                            cy={y}
                            r={isSelected ? 5 : 3}
                            stroke={isSelected ? 'var(--surface)' : 'none'}
                            strokeWidth="2"
                          />
                        )}
                        {r.wickets > 0 && (
                          <g transform={'translate(' + (x + (bars ? n * 9 - 4 : 0)) + ',' + (y - 9) + ')'}>
                            <circle r="5.5" fill="url(#whiteCricketBall)" stroke="#080808" strokeWidth="0.9" />
                            <path
                              d="M-2.3 -4.2c1.8 2.4 1.8 6 0 8.4M2.3 -4.2c-1.8 2.4-1.8 6 0 8.4"
                              stroke="#d41514"
                              strokeWidth="1.15"
                              strokeDasharray="1.4 1"
                              fill="none"
                            />
                          </g>
                        )}
                      </g>
                    )
                  })}
                </g>
              ))}
            </svg>
            <div className="over-strip" role="group" aria-label="Select over">
              {Array.from({ length: m.overs }, (_, i) => (
                <button
                  key={i}
                  disabled={!series[0]?.[i] && !series[1]?.[i]}
                  onFocus={() => setOver(i)}
                  onClick={() => setOver(i)}
                  aria-pressed={selected === i}
                  aria-label={'Over ' + (i + 1)}
                >
                  {i + 1}
                </button>
              ))}
            </div>
          </div>

          <div className="over-summary" aria-live="polite">
            <div className="over-summary-head">
              <strong>Over {selected + 1}</strong>
              <span>{bars ? 'Runs in over' : 'Cumulative total'}</span>
            </div>
            <div className="over-teams">
              {series.map((rows, i) => {
                const row = rows[selected]
                return (
                  <div key={i} className="over-team-row">
                    <b className={i ? 'chrome' : 'crimson'}>{m.teams[i]!.name}</b>
                    <span>
                      {row
                        ? plural(row[value], 'run') + ' · ' + plural(row.wickets, 'wicket')
                        : 'Yet to bat'}
                    </span>
                  </div>
                )
              })}
            </div>
          </div>

          <div className="insights-cards">
            <div className="stat-tile solid-dark">
              <span>Boundaries ({boundaries})</span>
              <b>
                {plural(fours, 'four')} · {plural(sixes, 'six', 'sixes')}
              </b>
            </div>
            <div className="stat-tile">
              <span>Rotation (1–3s)</span>
              <b>{plural(onesToThrees, 'ball')}</b>
            </div>
            <div className="stat-tile">
              <span>Dot balls</span>
              <b>{plural(dots, 'dot')}</b>
            </div>
            {!f.complete && (
              <div className="stat-tile accent">
                <span>Current partnership</span>
                <b>
                  {plural(stand.reduce((n, b) => n + b.runs, 0), 'run')} (
                  {plural(stand.filter((b) => b.legal).length, 'ball')})
                </b>
              </div>
            )}
          </div>
        </>
      )}
    </section>
  )
}
