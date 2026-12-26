import { useEffect, useState } from 'react'
import { base } from '../../shared/api/config'
import { isPushSupported, urlBase64ToUint8Array } from './pushHelpers'

export type PushState = 'unsupported' | 'denied' | 'prompt' | 'enabled' | 'unavailable' | 'busy'

export function useWicketPush(matchId = 'demo') {
  const supported = isPushSupported()
  const [state, setState] = useState<PushState>(() => {
    if (!supported) return 'unsupported'
    if (Notification.permission === 'denied') return 'denied'
    return 'prompt'
  })

  useEffect(() => {
    if (!supported) return
    let active = true
    navigator.serviceWorker.ready
      .then((reg) => reg.pushManager.getSubscription())
      .then((sub) => {
        if (!active) return
        if (Notification.permission === 'denied') setState('denied')
        else if (sub) setState('enabled')
        else setState('prompt')
      })
      .catch(() => {
        /* Ignore in dev without registered SW */
      })
    return () => {
      active = false
    }
  }, [supported])

  async function toggle() {
    if (!supported || state === 'busy') return
    if (state === 'enabled') {
      setState('busy')
      try {
        const reg = await navigator.serviceWorker.ready
        const sub = await reg.pushManager.getSubscription()
        if (sub) {
          await fetch(base + '/push/unsubscribe', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ endpoint: sub.endpoint }),
          }).catch(() => {})
          await sub.unsubscribe()
        }
        setState('prompt')
      } catch {
        setState('unavailable')
      }
      return
    }

    setState('busy')
    try {
      const perm = await Notification.requestPermission()
      if (perm !== 'granted') {
        setState(perm === 'denied' ? 'denied' : 'prompt')
        return
      }
      const keyRes = await fetch(base + '/push/vapid-key', { cache: 'no-store' })
      if (!keyRes.ok) throw new Error('VAPID unavailable')
      const { publicKey } = (await keyRes.json()) as { publicKey: string }
      const reg = await navigator.serviceWorker.ready
      const sub = await reg.pushManager.subscribe({
        userVisibleOnly: true,
        applicationServerKey: urlBase64ToUint8Array(publicKey),
      })
      const json = sub.toJSON()
      const res = await fetch(base + '/push/subscribe', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          matchId,
          endpoint: sub.endpoint,
          keys: { p256dh: json.keys?.p256dh ?? '', auth: json.keys?.auth ?? '' },
        }),
      })
      if (!res.ok) throw new Error('Subscribe rejected')
      setState('enabled')
    } catch {
      setState(Notification.permission === 'denied' ? 'denied' : 'unavailable')
    }
  }

  return { state, toggle }
}
