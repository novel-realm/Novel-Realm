import { describe, expect, it } from 'vitest'
import { formatCasePlace, formatMessagePlace } from '@/features/admin/moderation/casefile/lib/case-place.formatters'
import type { ModerationCaseDetailResponse } from '@/lib/api/schema'
import { CONVERSATION_CASE, POST_CASE, REPLY_CASE, WRITTEN_MESSAGE } from '../../../../../../support/moderation-cases'

const about = (kind: ModerationCaseDetailResponse['summary']['kind'], open: Partial<ModerationCaseDetailResponse> = {}) => ({
  ...POST_CASE,
  ...open,
  summary: { ...POST_CASE.summary, kind },
})

describe('formatCasePlace', () => {
  it('names the novel and the chapter, without a chapter the server does not know', () => {
    expect(formatCasePlace(about('PASSAGE_COMMENT', { chapter: 1214 }))).toBe('Shadow Slave, chapitre\u00a01\u202f214')
    expect(formatCasePlace(POST_CASE)).toBe('Shadow Slave')
  })

  it('says what is missing when the novel is', () => {
    expect(formatCasePlace(about('POST', { novelTitle: null }))).toBe('Sans roman')
    expect(formatCasePlace(about('REVIEW', { novelTitle: null }))).toBe('Roman inconnu')
  })

  it('names whose post a reply stands under, unless the post is gone', () => {
    expect(formatCasePlace(REPLY_CASE)).toBe('Post de Mirobole')
    expect(formatCasePlace({ ...REPLY_CASE, thread: REPLY_CASE.thread.slice(1) })).toBe('Post supprimé')
  })

  it('names the other side of a private talk', () => {
    expect(formatCasePlace(CONVERSATION_CASE)).toBe('Avec Petitchat')
    expect(formatCasePlace(about('MESSAGE'))).toBe('Envoyé à Hadriel')
    expect(formatCasePlace(about('MESSAGE', { reports: [] }))).toBe('Conversation privée')
    expect(formatCasePlace({ ...CONVERSATION_CASE, reports: [] })).toBe('Conversation privée')
  })

  it('names the parts of a profile', () => {
    expect(formatCasePlace(about('MEMBER'))).toBe('Pseudo, photo et bio')
  })
})

describe('formatMessagePlace', () => {
  it('names the novel, the feed, or a title kept private', () => {
    expect(formatMessagePlace(WRITTEN_MESSAGE)).toBe('Shadow Slave, ch.\u00a0388')
    expect(formatMessagePlace({ ...WRITTEN_MESSAGE, kind: 'REPLY', novelTitle: null })).toBe('Fil')
    expect(formatMessagePlace({ ...WRITTEN_MESSAGE, novelTitle: null })).toBe('Titre caché')
  })
})
