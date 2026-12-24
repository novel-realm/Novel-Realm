import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { NovelsScreen } from '@/features/admin/novels'
import type { NovelInsightResponse } from '@/lib/api/schema'
import { askedUrls } from '../../../../../../support/asked-urls'
import { novelAnswer, PERIOD, sourceAnswer } from '../../../../../../support/reading-answers'
import { renderAdminRoute } from '../../../../../../support/render-admin-route'
import { stubApi } from '../../../../../../support/stub-api'

const NOVELS = 'GET /api/admin/insight/novels'
const SOURCES = 'GET /api/admin/insight/sources'
const HOUR_MS = 3_600_000

const slave = novelAnswer({
  novelId: 1,
  sources: ['chikari', 'novelbin'],
  readers: 38,
  previousReaders: 27,
  readingTimeMs: 38 * HOUR_MS,
  finishedChapters: 2237,
  comments: 59,
  libraryMembers: 46,
  duplicated: true,
})

const magus = novelAnswer({ novelId: 2, title: 'Supreme Magus', author: 'Legion20', readers: 5, previousReaders: 10, comments: 80 })

const family = novelAnswer({ novelId: 3, title: 'Trash of the Count’s Family', author: null, readers: 11, previousReaders: 3 })

const beacon = novelAnswer({ novelId: null, title: 'Le Phare éteint', author: 'maud_verrier', sources: ['wattpad'], readers: 2 })

function stubNovels(novels: readonly NovelInsightResponse[] = [slave, magus, family, beacon]) {
  return stubApi({
    [NOVELS]: { period: PERIOD, readers: 76, novels },
    [SOURCES]: { period: PERIOD, readers: 76, sources: [sourceAnswer('chikari'), sourceAnswer('royalroad')] },
  })
}

const renderNovels = () => renderAdminRoute({ path: '/admin/romans', page: <NovelsScreen /> })

const table = () => screen.findByRole('table', { name: 'Romans lus' })

const titles = () =>
  screen
    .getAllByRole('row')
    .slice(1)
    .map((row) => within(row).getAllByRole('cell')[0]?.textContent)

async function choose(menu: RegExp, option: string) {
  await userEvent.click(screen.getByRole('button', { name: menu }))
  await userEvent.click(await screen.findByRole('menuitemradio', { name: option }))
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('NovelsScreen', () => {
  it('shows what is read of each novel, against all the readers and the period before', async () => {
    stubNovels()
    renderNovels()

    const novels = await table()

    expect(
      within(novels).getByRole('row', {
        name: /Shadow Slave GuiltyThree Chikari, NovelBin 38 50\s% \+41\s% 38\sh\s00 1\sh\s00 2\s237 59 — 46/,
      }),
    ).toBeInTheDocument()
    expect(within(novels).getByRole('row', { name: /Supreme Magus .* −50\s%/ })).toBeInTheDocument()
    expect(within(novels).getByRole('row', { name: /Trash of the Count’s Family — Chikari 11 14\s% —/ })).toBeInTheDocument()
  })

  it('leads to a novel the catalogue holds, and nowhere for another', async () => {
    stubNovels()
    renderNovels()

    const novels = await table()

    expect(within(novels).getByRole('link', { name: 'Shadow Slave' })).toHaveAttribute('href', '/admin/romans/1')
    expect(within(novels).getByText('Le Phare éteint')).toBeInTheDocument()
    expect(within(novels).queryByRole('link', { name: 'Le Phare éteint' })).not.toBeInTheDocument()
  })

  it('asks the API again for a source, a group and a period', async () => {
    const api = stubNovels()

    renderNovels()
    await table()

    expect(askedUrls(api)).toContain('/api/admin/insight/novels?days=28&group=ALL')

    await choose(/^Source/, 'Royal Road')
    await vi.waitFor(() => {
      expect(askedUrls(api)).toContain('/api/admin/insight/novels?days=28&group=ALL&source=royalroad')
    })

    await choose(/derniers jours$/, '7 derniers jours')
    await vi.waitFor(() => {
      expect(askedUrls(api)).toContain('/api/admin/insight/novels?days=7&group=ALL&source=royalroad')
    })

    await choose(/^Source/, 'Toutes les sources')
    await vi.waitFor(() => {
      expect(askedUrls(api)).toContain('/api/admin/insight/novels?days=7&group=ALL')
    })
  })

  it('narrows the list to what rises, falls or is there twice', async () => {
    stubNovels()
    renderNovels()
    await table()

    await userEvent.click(screen.getByRole('button', { name: /^En hausse\s*1$/ }))
    expect(titles()).toEqual(['Shadow Slave'])

    await userEvent.click(screen.getByRole('button', { name: /^En baisse\s*1$/ }))
    expect(titles()).toEqual(['Supreme Magus'])

    await userEvent.click(screen.getByRole('button', { name: /^En double\s*1$/ }))
    expect(titles()).toEqual(['Shadow Slave'])

    await userEvent.click(screen.getByRole('button', { name: /^Tous\s*4$/ }))
    expect(titles()).toHaveLength(4)
  })

  it('finds a title or an author, whatever the accents, the capitals and the apostrophes', async () => {
    stubNovels()
    renderNovels()
    await table()

    const field = screen.getByRole('searchbox', { name: 'Chercher un titre, un auteur' })

    await userEvent.type(field, "count's")
    expect(titles()).toEqual(['Trash of the Count’s Family'])

    await userEvent.clear(field)
    await userEvent.type(field, 'PHARE ETEINT')
    expect(titles()).toEqual(['Le Phare éteint'])

    await userEvent.clear(field)
    await userEvent.type(field, ' legion')
    expect(titles()).toEqual(['Supreme Magus'])

    await userEvent.type(field, 'xyz')
    expect(screen.getByText('Aucun roman pour ces filtres.')).toBeInTheDocument()
  })

  it('sorts by a figure, the largest first, and leaves an unknown change last', async () => {
    stubNovels()
    renderNovels()
    await table()

    await userEvent.click(screen.getByRole('button', { name: 'Commentaires' }))
    expect(titles().slice(0, 2)).toEqual(['Supreme Magus', 'Shadow Slave'])

    await userEvent.click(screen.getByRole('button', { name: 'Évolution' }))
    expect(titles().slice(0, 2)).toEqual(['Shadow Slave', 'Supreme Magus'])
  })

  it('shows twenty novels at a time', async () => {
    stubNovels(Array.from({ length: 25 }, (_, rank) => novelAnswer({ novelId: rank + 1, title: `Novel ${String(rank + 1)}` })))
    renderNovels()
    await table()

    expect(titles()).toHaveLength(20)
    expect(screen.getByText(/1 à 20 sur 25/)).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Page suivante' }))

    expect(titles()).toEqual(['Novel 21', 'Novel 22', 'Novel 23', 'Novel 24', 'Novel 25'])
  })

  it('says why the novels cannot be read, and tries again', async () => {
    const answers = [
      Response.json({ message: 'Serveur en maintenance.' }, { status: 503 }),
      { period: PERIOD, readers: 76, novels: [slave] },
    ]

    stubApi({ [NOVELS]: () => answers.shift() ?? null, [SOURCES]: { period: PERIOD, readers: 0, sources: [] } })
    renderNovels()

    expect(await screen.findByRole('alert')).toHaveTextContent('Serveur en maintenance.')

    await userEvent.click(screen.getByRole('button', { name: 'Réessayer' }))

    expect(await screen.findByRole('link', { name: 'Shadow Slave' })).toBeInTheDocument()
  })
})
