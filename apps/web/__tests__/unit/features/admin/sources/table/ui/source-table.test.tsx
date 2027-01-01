import { screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { SourceTable } from '@/features/admin/sources'
import { firstRowBy } from '../../../../../../support/first-row-by'
import { metricAnswer, sourceAnswer } from '../../../../../../support/reading-answers'
import { renderWithClient } from '../../../../../../support/render-with-client'

const quiet = sourceAnswer('wattpad', {
  readers: metricAnswer({ total: 5, previousTotal: 10 }),
  addedLastWeek: 1,
  lastAddedAt: '2026-12-01T09:00:00Z',
})

const busy = sourceAnswer('chikari', {
  readers: metricAnswer({ total: 82, previousTotal: 63 }),
  readingTimeMs: 7_200_000,
  finishedChapters: 5075,
  novelsRead: 13,
  libraryNovels: 119,
  catalogueNovels: 1204,
  addedLastWeek: 46,
  lastAddedAt: '2026-12-20T09:00:00Z',
})

describe('SourceTable', () => {
  it.each([
    'Source',
    'Lecteurs',
    'Évolution',
    'Temps lu',
    'Chapitres finis',
    'Romans lus',
    'En bibliothèque',
    'Au catalogue',
    'Ajoutés 7 j',
    'Dernier ajout',
  ])('sorts by « %s »', async (column) => {
    renderWithClient(<SourceTable sources={[quiet, busy]} readers={90} />)

    expect(await firstRowBy(column)).toBe('Chikari')
  })

  it('leads to what is read on a source', () => {
    renderWithClient(<SourceTable sources={[busy]} readers={90} />)

    expect(screen.getByRole('link', { name: 'Chikari' })).toHaveAttribute('href', '/admin/sources/chikari')
  })

  it('leads to a source of a repository under its fixed name', () => {
    renderWithClient(<SourceTable sources={[sourceAnswer('lnreader:a%20b', {})]} readers={90} />)

    expect(screen.getByRole('link', { name: 'lnreader:a%20b' })).toHaveAttribute('href', '/admin/sources/lnreader:a%2520b')
  })
})
