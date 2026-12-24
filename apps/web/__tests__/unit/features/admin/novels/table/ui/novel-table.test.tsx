import { screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { NovelTable } from '@/features/admin/novels'
import { firstRowBy } from '../../../../../../support/first-row-by'
import { novelAnswer } from '../../../../../../support/reading-answers'
import { renderWithClient } from '../../../../../../support/render-with-client'

const HOUR_MS = 3_600_000

const quiet = novelAnswer({ novelId: 1, title: 'Zenith', readers: 4, readingTimeMs: 2 * HOUR_MS })

const busy = novelAnswer({
  novelId: 2,
  title: 'Arcane',
  readers: 9,
  readingTimeMs: 90 * HOUR_MS,
  finishedChapters: 400,
  comments: 12,
  reactions: 30,
  libraryMembers: 8,
})

describe('NovelTable', () => {
  it.each(['Roman', 'Lecteurs', 'Temps lu', 'Par lecteur', 'Chapitres finis', 'Commentaires', 'Réactions', 'En bibliothèque'])(
    'sorts by « %s »',
    async (column) => {
      renderWithClient(<NovelTable novels={[quiet, busy]} readers={10} />)

      expect(await firstRowBy(column)).toBe('Arcane')
    },
  )

  it('keeps two novels apart that share a title the catalogue does not hold', () => {
    const homonyms = ['Er Gen', 'Sing Shong'].map((author) => novelAnswer({ novelId: null, title: 'Zenith', author }))

    renderWithClient(<NovelTable novels={homonyms} readers={10} />)

    expect(screen.getAllByText('Zenith')).toHaveLength(2)
  })

  it('shows the first ten alone as an excerpt', () => {
    const novels = Array.from({ length: 12 }, (_, rank) => novelAnswer({ novelId: rank + 1 }))

    renderWithClient(<NovelTable novels={novels} readers={12} isExcerpt />)

    expect(screen.getAllByRole('link', { name: 'Shadow Slave' })).toHaveLength(10)
    expect(screen.queryByRole('button', { name: 'Page suivante' })).not.toBeInTheDocument()
  })
})
