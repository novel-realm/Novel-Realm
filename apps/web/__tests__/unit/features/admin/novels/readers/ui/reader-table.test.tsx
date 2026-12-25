import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import { ReaderTable } from '@/features/admin/novels/readers/ui/reader-table'
import type { NovelReaderResponse } from '@/lib/api/schema'
import { firstRowBy } from '../../../../../../support/first-row-by'

const quiet: NovelReaderResponse = {
  memberId: 2,
  pseudo: 'Zeph',
  source: 'novelbin',
  chapter: 3,
  readingTimeMs: 60_000,
  readingDays: 1,
  comments: 0,
  kept: false,
  lastReadAt: '2026-12-01T09:00:00Z',
}

const busy: NovelReaderResponse = {
  memberId: 1,
  pseudo: 'Arcadia',
  source: 'chikari',
  chapter: 429,
  readingTimeMs: 7_200_000,
  readingDays: 61,
  comments: 15,
  kept: true,
  lastReadAt: '2026-12-20T09:00:00Z',
}

const renderReaders = (chapters: number) =>
  render(
    <MemoryRouter>
      <ReaderTable readers={[quiet, busy]} chapters={chapters} />
    </MemoryRouter>,
  )

describe('ReaderTable', () => {
  it.each(['Membre', 'Source', 'Chapitre', 'Temps lu', 'Jours lus', 'Commentaires', 'En bibliothèque', 'Dernière lecture'])(
    'sorts by « %s »',
    async (column) => {
      renderReaders(2850)

      expect(await firstRowBy(column)).toBe('Arcadia')
    },
  )

  it('tells no progress in a novel whose chapters are not counted', () => {
    renderReaders(0)

    expect(screen.getByRole('row', { name: /^Arcadia Chikari 429 — 2\sh\s00/ })).toBeInTheDocument()
  })
})
