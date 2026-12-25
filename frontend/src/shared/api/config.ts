// Only public, same-origin paths belong in the browser bundle.
export const base = (import.meta.env.VITE_API_BASE_URL || '/api').replace(/\/+$/, '')
if (!/^\/[\w-]+(?:\/[\w-]+)*$/.test(base)) {
  throw new Error('VITE_API_BASE_URL must be a same-origin path such as /api')
}

export const healthPath = base + '/health'
