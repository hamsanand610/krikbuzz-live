import type { ChatEvent } from '../../shared/api/matchStream'

// Late HTTP responses and live frames can overlap after every reconnect.
export function mergeChat(current: ChatEvent[], incoming: ChatEvent[]) {
  const byId = new Map([...incoming, ...current].map((m) => [m.id, m]))
  return [...byId.values()]
    .sort((a, b) => a.createdAt - b.createdAt || a.id.localeCompare(b.id))
    .slice(-50)
}
