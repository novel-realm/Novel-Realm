import { describe, expect, it } from 'vitest'
import { formatDoneAt } from '@/features/admin/moderation/log/lib/done-at.formatters'

const NOW = new Date(2026, 11, 24, 21, 30)

describe('formatDoneAt', () => {
  it('writes the hour of today, and the day before it for the others', () => {
    expect(formatDoneAt(new Date(2026, 11, 24, 21, 8).toISOString(), NOW)).toBe('Aujourd’hui, 21:08')
    expect(formatDoneAt(new Date(2026, 11, 23, 17, 12).toISOString(), NOW)).toBe('23 déc., 17:12')
  })
})
