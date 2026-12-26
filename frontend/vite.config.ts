import crypto from 'node:crypto'
import fs from 'node:fs'
import path from 'node:path'
import { defineConfig, type Plugin } from 'vite'

function collectFiles(dir: string, root: string, out: string[] = []): string[] {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) {
      collectFiles(full, root, out)
    } else {
      const rel = '/' + path.relative(root, full).split(path.sep).join('/')
      if (rel !== '/sw.js') out.push(rel)
    }
  }
  return out
}

function krikbuzzPrecachePlugin(): Plugin {
  return {
    name: 'krikbuzz-precache-manifest',
    apply: 'build',
    closeBundle() {
      const distDir = path.resolve('dist')
      const swPath = path.join(distDir, 'sw.js')
      if (!fs.existsSync(swPath)) return
      const files = collectFiles(distDir, distDir).sort()
      const precacheUrls = Array.from(new Set(['/', ...files]))
      const hash = crypto.createHash('sha256')
      for (const rel of files) {
        const buf = fs.readFileSync(path.join(distDir, rel.slice(1)))
        hash.update(rel)
        hash.update(buf)
      }
      const version = hash.digest('hex').slice(0, 12)
      const template = fs.readFileSync(swPath, 'utf8')
      const rendered = template
        .replace('__BUILD_VERSION__', version)
        .replace('/*__PRECACHE_URLS__*/ []', JSON.stringify(precacheUrls))
      fs.writeFileSync(swPath, rendered, 'utf8')
    },
  }
}

export default defineConfig({
  plugins: [krikbuzzPrecachePlugin()],
  server: {
    host: '127.0.0.1',
    strictPort: true,
    proxy: {
      '/api': 'http://127.0.0.1:8080',
      '/ws': { target: 'http://127.0.0.1:8080', ws: true },
    },
  },
})
