import { describe, expect, it } from 'vitest'
import { advisedChoice, decisionOf, moveFor, movesOf } from '@/features/admin/moderation/decision/lib/choice.helpers'
import { POST_CASE } from '../../../../../../support/moderation-cases'

const MOVES = movesOf(POST_CASE)
const CHOICE = advisedChoice(POST_CASE, 'HIDE_UNTIL_CHAPTER')

describe('moveFor', () => {
  it('keeps a spoiler for those who have read that far, and hides the rest', () => {
    expect(moveFor('SPOILER', MOVES, 'HIDE')).toBe('HIDE_UNTIL_CHAPTER')
    expect(moveFor('SPAM', MOVES, 'HIDE_UNTIL_CHAPTER')).toBe('HIDE')
  })

  it('keeps a warning whatever the reason, and any move that still fits', () => {
    expect(moveFor('HARASSMENT', MOVES, 'WARN')).toBe('WARN')
    expect(moveFor('SPOILER', MOVES, 'WARN')).toBe('WARN')
    expect(moveFor('HARASSMENT', ['CLEAR_PROFILE', 'HIDE'], 'HIDE')).toBe('HIDE')
  })

  it('keeps the move of a case that offers no other', () => {
    expect(moveFor('SPOILER', ['HIDE', 'WARN'], 'HIDE')).toBe('HIDE')
  })
})

describe('decisionOf', () => {
  it('sends a chapter with the one move that takes it', () => {
    expect(decisionOf(CHOICE, 'Bonjour.').chapter).toBe(551)
    expect(decisionOf({ ...CHOICE, move: 'HIDE' }, 'Bonjour.').chapter).toBeNull()
  })

  it('sends no message when it is empty', () => {
    expect(decisionOf(CHOICE, '  ').message).toBeNull()
    expect(decisionOf(CHOICE, ' Bonjour. ').message).toBe('Bonjour.')
  })
})
