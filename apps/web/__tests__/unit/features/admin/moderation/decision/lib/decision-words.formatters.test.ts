import { describe, expect, it } from 'vitest'
import { formatDecision, formatDecisionNotice } from '@/features/admin/moderation/decision/lib/decision-words.formatters'
import type { Choice } from '@/features/admin/moderation/decision/types/choice.types'

const HIDE: Choice = { move: 'HIDE', reason: 'SPAM', chapter: '0', suspension: null }
const UNTIL: Choice = { move: 'HIDE_UNTIL_CHAPTER', reason: 'SPOILER', chapter: '540', suspension: null }

describe('formatDecision', () => {
  it('says what the button does, the suspension included', () => {
    expect(formatDecision(HIDE)).toBe('Masquer le message')
    expect(formatDecision({ ...HIDE, suspension: 'SEVEN_DAYS' })).toBe('Masquer et suspendre 7 jours')
    expect(formatDecision({ ...HIDE, move: 'WARN', suspension: 'FINAL' })).toBe('Avertir et suspendre définitivement')
  })

  it('names the chapter a post waits for once there is one', () => {
    expect(formatDecision(UNTIL)).toBe('Cacher jusqu’au chapitre 540')
    expect(formatDecision({ ...UNTIL, chapter: '' })).toBe('Cacher jusqu’à un chapitre')
  })
})

describe('formatDecisionNotice', () => {
  it('tells the author in English what happened, why, and what they lose', () => {
    expect(formatDecisionNotice(UNTIL)).toBe('Only readers who have reached chapter 540 can see your post. Reason: spoiler.')
    expect(formatDecisionNotice({ ...HIDE, suspension: 'ONE_DAY' })).toBe(
      'Your message has been hidden. Reason: spam. You cannot post for 1 day.',
    )
    expect(formatDecisionNotice({ ...HIDE, move: 'CLEAR_PROFILE', suspension: 'FINAL' })).toBe(
      'Your picture and your bio have been removed. Reason: spam. You can no longer post.',
    )
  })

  it('leaves out a reason that says nothing', () => {
    expect(formatDecisionNotice({ ...HIDE, move: 'WARN', reason: 'OTHER' })).toBe('This is a warning about something you posted.')
    expect(formatDecisionNotice({ ...HIDE, move: 'MARK_SPOILER', reason: 'OTHER' })).toBe(
      'Your message is now marked as a spoiler: readers tap it to read it.',
    )
  })
})
