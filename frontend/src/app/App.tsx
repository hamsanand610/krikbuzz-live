import { memo, useState } from 'react'
import { HealthPanel } from '../features/health/HealthPanel'
import { Account, Dialog } from '../features/authentication/Account'
import { useMatch } from '../features/match/useMatch'
import { Scoreboard } from '../features/match/Scoreboard'
import { Feed, Side } from '../features/match/Feed'
import { Detail, Insights, Scorecard } from '../features/match/Details'
import { PlayingXI, SeriesHub } from '../features/match/Hub'
import { formatRelativeAge } from '../features/offline/scorecardCache'
import { useInstallPrompt } from '../features/offline/useInstallPrompt'
import { useWicketPush } from '../features/notifications/useWicketPush'

const sections = ['Match Centre', 'Scorecard', 'Insights', 'Playing XI', 'Series & News']
const shortSections = ['Live', 'Scorecard', 'Insights', 'Squads', 'Series']
const icons = [
  'M2 12h5l3-8 4 16 3-8h5',
  'M4 4h16v16H4zM4 10h16M4 15h16M11 10v10',
  'M4 20V10m8 10V4m8 16v-7',
  'M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2M9 7a4 4 0 1 0 0-8 4 4 0 0 0 0 8ZM22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75',
  'M4 6h16M4 12h16M4 18h10',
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
  const push = useWicketPush('demo')
  const bellLabel =
    push.state === 'enabled'
      ? 'Wicket alerts enabled (click to disable)'
      : push.state === 'denied'
        ? 'Wicket alerts blocked by browser permission'
        : push.state === 'unsupported'
          ? 'Wicket push alerts unsupported in this browser'
          : push.state === 'unavailable'
            ? 'Wicket alerts temporarily unavailable'
            : 'Enable wicket alerts'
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
              <span className="nav-full">{s}</span>
              <span className="nav-short">{shortSections[i]}</span>
            </button>
          ))}
        </nav>
        <div className="tools">
          <span className={'status ' + status} role="status">
            {status === 'live' ? 'Connected' : status}
          </span>
          <button
            type="button"
            className={'push-bell ' + push.state}
            disabled={push.state === 'unsupported' || push.state === 'denied' || push.state === 'busy'}
            aria-pressed={push.state === 'enabled'}
            aria-label={bellLabel}
            title={bellLabel}
            onClick={() => void push.toggle()}
          >
            <svg viewBox="0 0 24 24" aria-hidden="true">
              <path d="M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9m-4.27 13a2 2 0 0 1-3.46 0" />
            </svg>
          </button>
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
  const { match: m, chat, commentary, summaries, status, syncedAt, notice, dismiss, retry, motion } = useMatch()
  const installPrompt = useInstallPrompt()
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
              <div className={'warning' + (status === 'offline' ? ' offline' : '')} role="status">
                {status === 'offline'
                  ? 'Offline · Last updated ' + (syncedAt ? formatRelativeAge(syncedAt) : 'from cache') + ' (cached scorecard)'
                  : status === 'connecting'
                    ? 'Connecting…'
                    : 'Reconnecting to match…'}
              </div>
            )}
            {installPrompt.canInstall && (
              <div className="notice pwa-install" role="region" aria-label="Install app">
                <span>Install Krikbuzz Live for offline scorecard access.</span>
                <button className="sign" type="button" onClick={() => void installPrompt.install()}>
                  Install
                </button>
                <button type="button" onClick={installPrompt.dismiss} aria-label="Dismiss install prompt">
                  ×
                </button>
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
                <Feed m={m} commentary={commentary} summaries={summaries} select={select} />
              ) : tab === 1 ? (
                <Scorecard m={m} profile={select} />
              ) : tab === 2 ? (
                <Insights m={m} />
              ) : tab === 3 ? (
                <PlayingXI m={m} profile={select} />
              ) : (
                <SeriesHub m={m} goLive={() => go(0)} profile={select} />
              )}
              <Side m={m} chat={chat} select={select} profile={select} />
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
