export async function checkHealth(path: string, signal: AbortSignal): Promise<void> {
  const response = await fetch(path, {
    signal: AbortSignal.any([signal, AbortSignal.timeout(5000)]),
    headers: { Accept: 'application/json' },
    cache: 'no-store',
    credentials: 'omit',
    redirect: 'error',
  })
  const type = response.headers.get('content-type')?.split(';')[0]?.trim().toLowerCase()
  if (response.status !== 200 || type !== 'application/json') {
    throw new Error('Unexpected health response')
  }

  const data: unknown = await response.json()
  if (typeof data !== 'object' || data === null || !('status' in data)
    || data.status !== 'ok' || Object.keys(data).length !== 1) {
    throw new Error('Invalid health payload')
  }
}
