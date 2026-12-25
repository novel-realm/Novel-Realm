import { describe, expect, it } from 'vitest'
import { neighbourOf } from '@/features/admin/moderation/queue/lib/case-order.helpers'
import { CASES } from '../../../../../../support/moderation-cases'

describe('neighbourOf', () => {
  it('goes from one case to the next and back, round the ends of the list', () => {
    expect(neighbourOf(CASES, 11, 1)).toBe(12)
    expect(neighbourOf(CASES, 13, 1)).toBe(11)
    expect(neighbourOf(CASES, 13, -1)).toBe(12)
    expect(neighbourOf(CASES, 11, -1)).toBe(13)
  })

  it('goes to an end of the list from a case that left it', () => {
    expect(neighbourOf(CASES, 99, 1)).toBe(11)
    expect(neighbourOf(CASES, 99, -1)).toBe(13)
  })

  it('has nowhere to go when no other case waits', () => {
    expect(neighbourOf(CASES.slice(0, 1), 11, 1)).toBeNull()
    expect(neighbourOf(CASES.slice(0, 1), 11, -1)).toBeNull()
  })
})
