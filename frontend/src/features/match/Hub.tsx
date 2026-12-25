import { useState } from 'react'
import { current, overs, player, plural, rate, short, type Match } from './model'
import { Crest } from './Scoreboard'

const upcomingFixtures = [
  {
    id: 'fix-1',
    title: 'Match 2 · Coastal T20 Trophy',
    teams: 'Silver Ridge Kites vs Coral Reef Comets',
    venue: 'Ridge Oval, Harbour City',
    when: 'Next cycle · Scheduled',
  },
  {
    id: 'fix-2',
    title: 'Match 3 · Coastal T20 Trophy',
    teams: 'Coral Reef Comets vs Silver Ridge Kites',
    venue: 'Comet Pavilion, Bayfront',
    when: 'Day 2 · Scheduled',
  },
  {
    id: 'fix-3',
    title: 'Final · Coastal T20 Trophy',
    teams: 'Top Seed vs Challenger',
    venue: 'National T20 Arena',
    when: 'Series Finale · Scheduled',
  },
]

const seriesDispatches = [
  {
    tag: 'Series Dispatch',
    title: 'Coastal T20 Trophy: Powerplay aggression sets early tempo',
    summary:
      'Both Coral Reef Comets and Silver Ridge Kites have prioritised boundary-hitting inside overs 1–6, making early breakthroughs decisive.',
  },
  {
    tag: 'Tactical Note',
    title: 'Death-over variations remain key on true batting surfaces',
    summary:
      'With short square boundaries at Comet Pavilion, yorkers and slower-ball changes in overs 16–20 consistently swing tight chases.',
  },
  {
    tag: 'Format Guide',
    title: 'Continuous 20-over T20 simulation with live WebSocket replay',
    summary:
      'Every legal delivery, extra, wicket, and innings transition is persisted in sequence and replayed automatically on reconnect.',
  },
]

export function PlayingXI({ m, profile }: { m: Match; profile: (id: string) => void }) {
  const f = current(m)
  const [teamIdx, setTeamIdx] = useState(() => Math.max(0, m.teams.findIndex((t) => t.id === f.team)))
  const team = m.teams[teamIdx] ?? m.teams[0]!
  const bat = m.batting.filter((b) => {
    const inn = m.innings.find((i) => i.team === team.id)
    return inn ? b.innings === inn.innings : false
  })
  const bowl = m.bowling.filter((b) => {
    const inn = m.innings.find((i) => i.team !== team.id)
    return inn ? b.innings === inn.innings : false
  })

  return (
    <section className="panel squads">
      <div className="panelTitle">
        <div>
          <span className="eyebrow">Match squads · 11 players</span>
          <h2>Playing XI</h2>
        </div>
        <div className="switch">
          {m.teams.map((t, i) => (
            <button key={t.id} aria-pressed={teamIdx === i} onClick={() => setTeamIdx(i)}>
              <Crest id={t.id} />
              {short(t.name)}
            </button>
          ))}
        </div>
      </div>

      <div className="squad-grid">
        {team.players.map((p, idx) => {
          const b = bat.find((x) => x.player === p.id)
          const o = bowl.find((x) => x.player === p.id)
          const onCrease = p.id === f.striker || p.id === f.nonStriker
          const isBowler = p.id === f.bowler
          const initials = short(p.name).slice(0, 2).toUpperCase()
          return (
            <button
              key={p.id}
              className={'squad-card' + (onCrease || isBowler ? ' active' : '')}
              onClick={() => profile(p.id)}
            >
              <div className={'squad-avatar ' + team.id}>{initials}</div>
              <div className="squad-info">
                <div className="squad-name-row">
                  <span className="squad-num">#{idx + 1}</span>
                  <b>{p.name}</b>
                  {p.id === f.striker && <span className="badge-live">On strike</span>}
                  {isBowler && !f.complete && <span className="badge-live">Bowling</span>}
                </div>
                <small className="squad-role">
                  {p.role.toLowerCase().replace('_', ' ')} · {team.name}
                </small>
                <div className="squad-stats">
                  {b ? (
                    <span>
                      Bat: <b>{b.runs}</b> ({b.balls}b · SR {rate(b.strikeRate)})
                    </span>
                  ) : null}
                  {o ? (
                    <span>
                      Bowl: <b>{o.wickets}/{o.conceded}</b> ({overs(o.balls)} ov)
                    </span>
                  ) : null}
                  {!b && !o && <span className="muted">Tap for match profile</span>}
                </div>
              </div>
              <span className="chev">›</span>
            </button>
          )
        })}
      </div>
    </section>
  )
}

export function SeriesHub({
  m,
  goLive,
  profile,
}: {
  m: Match
  goLive: () => void
  profile: (id: string) => void
}) {
  const f = current(m)
  const battingTeam = m.teams.find((t) => t.id === f.team)!
  const otherTeam = m.teams.find((t) => t.id !== f.team)!
  const overNum = Math.floor(f.legalBalls / 6) + 1
  const phase = overNum <= 6 ? 'Powerplay (1–6)' : overNum <= 15 ? 'Middle Overs (7–15)' : 'Death Overs (16–20)'
  const topBat = [...m.batting].sort((a, b) => b.runs - a.runs)[0]
  const topBowl = [...m.bowling].sort((a, b) => b.wickets - a.wickets || a.conceded - b.conceded)[0]

  return (
    <section className="panel series-hub">
      <div className="panelTitle">
        <div>
          <span className="eyebrow">Coastal T20 Trophy · Demo Series</span>
          <h2>Series, Schedule & Editorial</h2>
        </div>
      </div>

      <div className="live-banner-card">
        <div>
          <span className="eyebrow">{f.complete ? 'Result' : 'Live Match · ' + phase}</span>
          <h3>
            {battingTeam.name} {f.runs}/{f.wickets} ({f.overs} ov)
          </h3>
          <small>
            vs {otherTeam.name} · CRR {rate(f.currentRate)} · Cycle #{m.cycle}
          </small>
        </div>
        <button className="sign" onClick={goLive}>
          Open Live Centre
        </button>
      </div>

      <div className="leaders-row">
        <button
          className="stat-tile solid-dark leader-btn"
          disabled={!topBat}
          onClick={() => topBat && profile(topBat.player)}
        >
          <span>Leading Run-Scorer (Match)</span>
          <b>{topBat ? player(m, topBat.player)?.name : 'Innings starting'}</b>
          <small>
            {topBat ? plural(topBat.runs, 'run') + ' (' + plural(topBat.balls, 'ball') + ')' : '–'}
          </small>
        </button>
        <button
          className="stat-tile accent leader-btn"
          disabled={!topBowl}
          onClick={() => topBowl && profile(topBowl.player)}
        >
          <span>Leading Wicket-Taker (Match)</span>
          <b>{topBowl ? player(m, topBowl.player)?.name : 'Yet to strike'}</b>
          <small>
            {topBowl
              ? plural(topBowl.wickets, 'wicket') + ' for ' + plural(topBowl.conceded, 'run')
              : '–'}
          </small>
        </button>
      </div>

      <div className="hub-section">
        <span className="eyebrow">Upcoming fixtures</span>
        <h3>Series Schedule</h3>
        <div className="fixture-list">
          {upcomingFixtures.map((fx) => (
            <div key={fx.id} className="fixture-card">
              <div>
                <small className="fixture-meta">{fx.title}</small>
                <b>{fx.teams}</b>
                <small>{fx.venue}</small>
              </div>
              <span className="schedule-pill">{fx.when}</span>
            </div>
          ))}
        </div>
      </div>

      <div className="hub-section">
        <span className="eyebrow">Cricket Journal</span>
        <h3>News & Tactical Briefs</h3>
        <div className="news-list">
          {seriesDispatches.map((n) => (
            <article key={n.title} className="news-card">
              <span className="role-pill">{n.tag}</span>
              <h4>{n.title}</h4>
              <p>{n.summary}</p>
            </article>
          ))}
        </div>
      </div>
    </section>
  )
}
