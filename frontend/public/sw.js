const BUILD_VERSION = '__BUILD_VERSION__'
const PRECACHE_CACHE = 'krikbuzz-precache-' + BUILD_VERSION
const PRECACHE_URLS = /*__PRECACHE_URLS__*/ []

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches
      .open(PRECACHE_CACHE)
      .then((cache) => cache.addAll(PRECACHE_URLS))
      .then(() => self.skipWaiting()),
  )
})

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) =>
        Promise.all(
          keys
            // Delete ONLY obsolete Krikbuzz-owned caches; never touch unrelated origin caches.
            .filter((k) => k.startsWith('krikbuzz-') && k !== PRECACHE_CACHE)
            .map((k) => caches.delete(k)),
        ),
      )
      .then(() => self.clients.claim()),
  )
})

self.addEventListener('message', (event) => {
  if (event.data && event.data.type === 'SKIP_WAITING') {
    self.skipWaiting()
  }
})

self.addEventListener('fetch', (event) => {
  const { request } = event
  if (request.method !== 'GET') return

  const url = new URL(request.url)
  if (url.origin !== self.location.origin) return

  // Strictly never intercept WebSockets or any API endpoint (auth, chat, ask, predictions, admin, health).
  if (url.pathname.startsWith('/api/') || url.pathname.startsWith('/ws')) return

  // Navigation: network-first with precached /index.html offline fallback.
  if (request.mode === 'navigate') {
    event.respondWith(
      fetch(request)
        .then((response) => {
          if (response.ok) {
            const copy = response.clone()
            caches.open(PRECACHE_CACHE).then((c) => c.put('/index.html', copy))
          }
          return response
        })
        .catch(() => caches.match('/index.html')),
    )
    return
  }

  // All precached static/hashed assets (JS, CSS, WOFF2 fonts, icons, SVGs, manifest, stadium): cache-first.
  event.respondWith(
    caches.match(request).then(
      (hit) =>
        hit ||
        fetch(request).then((response) => {
          if (response.ok) {
            const copy = response.clone()
            caches.open(PRECACHE_CACHE).then((c) => c.put(request, copy))
          }
          return response
        }),
    ),
  )
})

self.addEventListener('push', (event) => {
  let payload = {
    title: 'Krikbuzz Live · Wicket',
    body: 'A wicket has fallen in the live match.',
    url: '/',
    tag: 'krikbuzz-wicket',
  }
  if (event.data) {
    try {
      payload = { ...payload, ...event.data.json() }
    } catch {
      payload.body = event.data.text() || payload.body
    }
  }
  event.waitUntil(
    self.registration.showNotification(payload.title, {
      body: payload.body,
      icon: '/icons/icon-192.png',
      badge: '/icons/icon-192.png',
      tag: payload.tag,
      data: { url: payload.url || '/' },
    }),
  )
})

self.addEventListener('notificationclick', (event) => {
  event.notification.close()
  const targetUrl = (event.notification.data && event.notification.data.url) || '/'
  event.waitUntil(
    clients.matchAll({ type: 'window', includeUncontrolled: true }).then((list) => {
      for (const client of list) {
        if ('focus' in client) {
          client.focus()
          if ('navigate' in client) return client.navigate(targetUrl)
          return client
        }
      }
      return clients.openWindow(targetUrl)
    }),
  )
})
