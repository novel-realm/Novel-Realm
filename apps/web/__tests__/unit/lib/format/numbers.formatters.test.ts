import { describe, expect, it } from 'vitest'
import { shareOf } from '@/lib/format/numbers.formatters'

describe('shareOf', () => {
  it('divides a part by its whole', () => {
    expect(shareOf(3, 12)).toBe(0.25)
  })

  it('is nothing of an empty whole', () => {
    expect(shareOf(0, 0)).toBe(0)
  })
})
