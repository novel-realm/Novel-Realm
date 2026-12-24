import { screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { ChapterTable } from '@/features/admin/novels'
import type { ChapterInsightResponse } from '@/lib/api/schema'
import { firstRowBy } from '../../../../../../support/first-row-by'
import { renderWithClient } from '../../../../../../support/render-with-client'

const quiet: ChapterInsightResponse = {
  novelId: 2,
  novelTitle: 'Zenith',
  chapterId: 20,
  chapter: 90,
  passageComments: 1,
  chapterComments: 0,
  reactions: 0,
  quotes: 0,
  spoilers: 0,
  members: 1,
  lastAt: '2026-12-01T09:00:00Z',
}

const busy: ChapterInsightResponse = {
  novelId: 1,
  novelTitle: 'Arcane',
  chapterId: 10,
  chapter: 214,
  passageComments: 14,
  chapterComments: 2,
  reactions: 44,
  quotes: 3,
  spoilers: 1,
  members: 12,
  lastAt: '2026-12-20T09:00:00Z',
}

describe('ChapterTable', () => {
  it('names the novel of each chapter, and leads to it', () => {
    renderWithClient(<ChapterTable chapters={[quiet, busy]} />)

    expect(screen.getByRole('row', { name: /^Arcane 214 16/ })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Arcane' })).toHaveAttribute('href', '/admin/romans/1')
  })

  it.each([
    'Roman',
    'Commentaires',
    'Sur un passage',
    'En fin de chapitre',
    'Réactions',
    'Citations',
    'Marqués spoiler',
    'Membres',
    'Dernier',
  ])('sorts by « %s »', async (column) => {
    renderWithClient(<ChapterTable chapters={[quiet, busy]} />)

    expect(await firstRowBy(column)).toBe('Arcane')
  })
})
