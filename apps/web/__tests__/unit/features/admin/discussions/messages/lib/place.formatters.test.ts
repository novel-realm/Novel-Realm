import { expect, it } from 'vitest'
import { formatPlace } from '@/features/admin/discussions/messages/lib/place.formatters'

it('names the novel and the chapter, without the one that is unknown', () => {
  expect(formatPlace({ kind: 'PASSAGE_COMMENT', novelTitle: 'Shadow Slave', chapter: 1200 })).toMatch(/^Shadow Slave, ch\.\s1\s200$/)
  expect(formatPlace({ kind: 'PASSAGE_COMMENT', novelTitle: 'Shadow Slave', chapter: 0 })).toBe('Shadow Slave')
  expect(formatPlace({ kind: 'REVIEW', novelTitle: 'Shadow Slave', chapter: null })).toBe('Shadow Slave')
})

it('tells the feed from a title kept private', () => {
  expect(formatPlace({ kind: 'REPLY', novelTitle: null, chapter: null })).toBe('Fil')
  expect(formatPlace({ kind: 'CHAPTER_COMMENT', novelTitle: null, chapter: 12 })).toBe('Titre caché')
})
