import { describe, expect, it } from 'vitest'
import { formatWaiting } from '@/features/admin/moderation/queue/lib/waiting.formatters'

const NOW = new Date('2026-12-24T12:00:00Z')

describe('formatWaiting', () => {
  it.each([
    ['2026-12-24T11:59:50Z', '1\u00a0min'],
    ['2026-12-24T11:18:00Z', '42\u00a0min'],
    ['2026-12-24T09:30:00Z', '2\u00a0h'],
    ['2026-12-21T09:30:00Z', '3\u00a0j'],
  ])('writes the time since %s as %s', (since, words) => {
    expect(formatWaiting(since, NOW)).toBe(words)
  })
})
