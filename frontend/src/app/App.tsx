import { HealthPanel } from '../features/health/HealthPanel'

export function App() {
  return (
    <main>
      <header>
        <svg aria-hidden="true" width="36" height="36" viewBox="0 0 36 36">
          <g stroke="currentColor" strokeWidth="3" strokeLinecap="round">
            <path d="M7 10v22m7-22v22m7-22v22M6 5h8m4-2 6 3" />
            <circle cx="29" cy="17" r="4" fill="currentColor" />
          </g>
        </svg>
        Krikbuzz Live
      </header>
      <HealthPanel />
    </main>
  )
}
