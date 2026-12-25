import { describe, expect, it } from 'vitest'
import { formatMailState } from '@/features/admin/actions/lib/mail-state.formatters'
import { HIDDEN_MESSAGE } from '../../../../../support/moderation-cases'

const withMail = (waiting: boolean) => ({ ...HIDDEN_MESSAGE, mail: { text: 'Hello.', sentAt: null, waiting } })

describe('formatMailState', () => {
  it('waits, then says when the mail left', () => {
    expect(formatMailState(withMail(true))?.label).toBe('Prévu')
    expect(formatMailState(HIDDEN_MESSAGE)?.label).toBe('Envoyé')
  })

  it('says why a mail never left', () => {
    expect(formatMailState({ ...withMail(false), undoneAt: '2026-12-20T10:00:30Z' })?.detail).toMatch(/annulée/)
    expect(formatMailState(withMail(false))?.detail).toMatch(/levée/)
  })

  it('is nothing for an action the member was not told of', () => {
    expect(formatMailState({ ...HIDDEN_MESSAGE, mail: null })).toBeNull()
  })
})
