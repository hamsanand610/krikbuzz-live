import { memo, useState } from 'react'
import { HealthPanel } from '../features/health/HealthPanel'
import { Account, Dialog } from '../features/authentication/Account'
import { useMatch } from '../features/match/useMatch'
import { Scoreboard } from '../features/match/Scoreboard'
import { Feed, Side } from '../features/match/Feed'
import { Detail, Insights, Scorecard } from '../features/match/Details'

const sections = ['Match Centre', 'Scorecard', 'Insights']
const icons = [
  'M2 12h5l3-8 4 16 3-8h5',
  'M4 4h16v16H4zM4 10h16M4 15h16M11 10v10',
  'M4 20V10m8 10V4m8 16v-7',
]
const Header = memo(function Header({
  status,
  tab,
  go,
}: {
  status: string
  tab: number
  go: (n: number) => void
}) {
  const [theme, setTheme] = useState(document.documentElement.dataset.theme || 'system')
  return (
    <header>
      <div className="wrap">
        <button className="brand" onClick={() => go(0)}>
          <img alt="" src="/mark.svg" />
          Krikbuzz <span>Live</span>
        </button>
        <nav aria-label="Match">
          {sections.map((s, i) => (
            <button key={s} aria-current={tab === i ? 'page' : undefined} onClick={() => go(i)}>
              <svg aria-hidden="true" viewBox="0 0 24 24">
                <path d={icons[i]} />
              </svg>
              {s}
            </button>
          ))}
        </nav>
        <div className="tools">
          <span className={'status ' + status} role="status">
            {status === 'live' ? 'Connected' : status}
          </span>
          <label className="theme" title={'Theme: ' + theme}>
            <svg viewBox="0 0 24 24" aria-hidden="true">
              <path d="M21 13A9 9 0 0 1 11 3a8 8 0 1 0 10 10Z" />
            </svg>
            <select
              aria-label="Colour theme"
              value={theme}
              onChange={(e) => {
                const value = e.target.value
                document.documentElement.dataset.theme = value
                setTheme(value)
                try {
                  localStorage.setItem('theme', value)
                } catch {
                  /* private browsing */
                }
              }}
            >
              {['system', 'light', 'dark'].map((v) => (
                <option key={v} value={v}>
                  {v}
                </option>
              ))}
            </select>
          </label>
          <Account />
        </div>
      </div>
    </header>
  )
})

function Centre() {
  const { match: m, status, notice, dismiss, retry, motion } = useMatch()
  const [tab, setTab] = useState(0),
    [detail, select] = useState<number | string>()
  const [go] = useState(() => (n: number) => {
    setTab(n)
    if (n === 0) window.scrollTo(0, 0)
    else requestAnimationFrame(() => document.getElementById('section')?.scrollIntoView())
  })
  return (
    <>
      <Header status={status} tab={tab} go={go} />
      <main className="wrap">
        {!m ? (
          <section className="panel loading" role="status" aria-label="Loading live match">
            {status === 'unavailable' ? (
              <>
                Match unavailable.{' '}
                <button className="sign" onClick={retry}>
                  Retry
                </button>
              </>
            ) : (
              <div className="skeleton" aria-hidden="true">
                <div className="skel-ball-row">
                  <svg className="c-ball spinning" viewBox="0 0 24 24" aria-hidden="true">
                    <circle cx="12" cy="12" r="9.5" />
                    <path d="M7 5.5c3.5 4 3.5 9 0 13M17 5.5c-3.5 4-3.5 9 0 13" />
                  </svg>
                  <span>Syncing live match feed…</span>
                </div>
                <div className="skel-hero" />
                <div className="skel-row" />
                <div className="skel-row short" />
                <span className="sr-only">Loading live match…</span>
              </div>
            )}
          </section>
        ) : (
          <>
            {status !== 'live' && (
              <div className="warning">
                {status === 'connecting' ? 'Connecting…' : 'Reconnecting · Scores may be out of date'}
              </div>
            )}
            {notice && (
              <button aria-live="polite" className="notice" onClick={dismiss}>
                {notice} ×
              </button>
            )}
            <Scoreboard m={m} motion={motion} status={status} select={select} home={() => go(0)} />
            <div className="columns" id="section" key={m.cycle}>
              {tab === 0 ? (
                <Feed m={m} select={select} />
              ) : tab === 1 ? (
                <Scorecard m={m} profile={select} />
              ) : (
                <Insights m={m} />
              )}
              <Side m={m} select={select} profile={select} />
            </div>
            {detail !== undefined && (
              <Dialog
                title={typeof detail === 'number' ? 'Delivery details' : 'Player statistics'}
                close={() => select(undefined)}
              >
                <Detail id={detail} m={m} />
              </Dialog>
            )}
          </>
        )}
      </main>
    </>
  )
}
export function App() {
  return location.pathname === '/diagnostics' ? (
    <main className="wrap">
      <HealthPanel />
    </main>
  ) : (
    <Centre />
  )
}
