import { useEffect, useState } from 'react'
import { healthPath } from '../../shared/api/config'
import { checkHealth } from './checkHealth'

const messages = {
  checking: 'Checking the API…',
  ready: 'API responded successfully',
  failed: 'Could not verify the API. Check the server and try again.',
}

export function HealthPanel() {
  const [state, setState] = useState<keyof typeof messages>('checking')
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller
    checkHealth(healthPath, signal).then(
      () => { if (!signal.aborted) setState('ready') },
      () => { if (!signal.aborted) setState('failed') },
    )
    return () => controller.abort()
  }, [attempt])

  function retry() {
    setState('checking')
    setAttempt(previous => previous + 1)
  }

  return (
    <section aria-labelledby="health-heading">
      <h1 id="health-heading">Service health</h1>
      <code>GET {healthPath}</code>
      <p role="status" data-state={state}>{messages[state]}</p>
      <button type="button" onClick={retry} disabled={state === 'checking'}>
        Check again
      </button>
    </section>
  )
}
