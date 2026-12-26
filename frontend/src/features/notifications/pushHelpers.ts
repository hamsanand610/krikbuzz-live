export function urlBase64ToUint8Array(base64String: string): Uint8Array<ArrayBuffer> {
  const padding = '='.repeat((4 - (base64String.length % 4)) % 4)
  const b64 = (base64String + padding).replace(/-/g, '+').replace(/_/g, '/')
  const raw = atob(b64)
  const buf = new ArrayBuffer(raw.length)
  const out = new Uint8Array(buf)
  for (let i = 0; i < raw.length; i++) out[i] = raw.charCodeAt(i)
  return out
}

export function isPushSupported(
  win: unknown = typeof window !== 'undefined' ? window : undefined,
  nav: unknown = typeof navigator !== 'undefined' ? navigator : undefined,
): boolean {
  if (!win || typeof win !== 'object' || !nav || typeof nav !== 'object') return false
  const w = win as Record<string, unknown>
  const n = nav as Record<string, unknown>
  return 'Notification' in w && 'PushManager' in w && 'serviceWorker' in n
}
