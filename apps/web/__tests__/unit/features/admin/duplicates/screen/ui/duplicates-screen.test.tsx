import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { DuplicatesScreen } from '@/features/admin/duplicates'
import type { DuplicatedNovelResponse } from '@/lib/api/schema'
import { sheetAnswer } from '../../../../../../support/reading-answers'
import { renderAdminRoute } from '../../../../../../support/render-admin-route'
import { stubApi } from '../../../../../../support/stub-api'

const DUPLICATES = 'GET /api/admin/works/duplicates'
const MERGE = 'POST /api/admin/works/merge'

const slave: DuplicatedNovelResponse = {
  title: 'Shadow Slave',
  sameAuthor: true,
  works: [
    sheetAnswer(1, 'chikari', { readers: 48, comments: 130, reviews: 8 }),
    sheetAnswer(2, 'novelbin', { readers: 12 }),
    sheetAnswer(3, 'novelfrance', { readers: 5 }),
  ],
}

const viewpoint: DuplicatedNovelResponse = {
  title: 'Omniscient Reader’s Viewpoint',
  sameAuthor: false,
  works: [
    sheetAnswer(4, 'chikari', { author: 'Sing Shong', readers: 16, comments: 200 }),
    sheetAnswer(5, 'novelfrance', { author: 'singNsong', readers: 9 }),
  ],
}

const silent: DuplicatedNovelResponse = {
  title: 'Kill the Sun',
  sameAuthor: true,
  works: [sheetAnswer(6, 'chikari', { author: '', readers: 2 }), sheetAnswer(7, 'novelbin', { author: '' })],
}

const refusal = (message: string) => Response.json({ message }, { status: 409 })

/** What the page asked to merge, in order. */
function merges(api: ReturnType<typeof stubApi>): unknown[] {
  return api.mock.calls
    .filter(([, init]) => init?.method === 'POST')
    .map(([, init]): unknown => JSON.parse(typeof init?.body === 'string' ? init.body : 'null'))
}

const renderDuplicates = () => renderAdminRoute({ path: '/admin/doublons', page: <DuplicatesScreen /> })

async function askToMerge(title: string) {
  await userEvent.click(await screen.findByRole('button', { name: `Fusionner ${title}` }))

  return screen.getByRole('dialog', { name: `Fusionner ${title}` })
}

const confirm = (dialog: HTMLElement) => userEvent.click(within(dialog).getByRole('button', { name: 'Fusionner' }))

const titles = () =>
  screen
    .getAllByRole('link')
    .map(({ textContent }) => textContent)
    .filter((text) => [slave, viewpoint, silent].some(({ title }) => title === text))

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('DuplicatesScreen', () => {
  it('shows what the readers of each novel miss', async () => {
    stubApi({ [DUPLICATES]: { novels: [slave, viewpoint, silent] } })
    renderDuplicates()

    const table = await screen.findByRole('table', { name: 'À fusionner' })

    expect(within(table).getByRole('row', { name: /^Shadow Slave/ })).toHaveTextContent(
      /GuiltyThreeChikari 48, NovelBin 12, NovelFrance 5130817Fusionner$/,
    )
    expect(within(table).getByRole('row', { name: /Viewpoint/ })).toHaveTextContent(
      /Deux noms différentsChikari 16, NovelFrance 9200—9Fusionner$/,
    )
    expect(within(table).getByRole('row', { name: /^Kill the Sun/ })).toHaveTextContent(/—Chikari 2, NovelBin 1———Fusionner$/)
    expect(within(table).getByRole('link', { name: 'Shadow Slave' })).toHaveAttribute('href', '/admin/romans/1')
    expect(screen.getByText('26')).toBeInTheDocument()
  })

  it('sorts by the readers left apart', async () => {
    stubApi({ [DUPLICATES]: { novels: [silent, viewpoint, slave] } })
    renderDuplicates()
    await userEvent.click(await screen.findByRole('button', { name: 'À l’écart' }))

    expect(titles()).toEqual([slave.title, viewpoint.title, silent.title])

    await userEvent.click(screen.getByRole('button', { name: 'Commentaires' }))

    expect(titles()).toEqual([viewpoint.title, slave.title, silent.title])
  })

  it('merges the sheets one after the other into the most discussed one', async () => {
    let novels = [slave, viewpoint]

    const api = stubApi({
      [DUPLICATES]: () => ({ novels }),
      [MERGE]: () => {
        novels = [viewpoint]

        return {}
      },
    })

    renderDuplicates()

    const dialog = await askToMerge(slave.title)

    expect(dialog).toHaveAccessibleDescription(/Les 3 fiches partagent alors.*Cette action ne s’annule pas\./)
    expect(within(dialog).getByRole('combobox', { name: 'Fiche à garder' })).toHaveDisplayValue(/Chikari, 48\slecteurs, 130\scommentaires/)

    await confirm(dialog)

    expect(await screen.findByText(/Shadow Slave\s: 3\sfiches fusionnées/)).toBeInTheDocument()
    expect(merges(api)).toEqual([
      { keptNovelId: 1, absorbedNovelId: 2 },
      { keptNovelId: 1, absorbedNovelId: 3 },
    ])
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    await vi.waitFor(() => {
      expect(titles()).toEqual([viewpoint.title])
    })
  })

  it('keeps another sheet when asked to, the authors telling two novels apart', async () => {
    const api = stubApi({ [DUPLICATES]: { novels: [viewpoint] }, [MERGE]: {} })

    renderDuplicates()

    const dialog = await askToMerge(viewpoint.title)

    await userEvent.selectOptions(
      within(dialog).getByRole('combobox'),
      within(dialog).getByRole('option', { name: /NovelFrance.*singNsong/ }),
    )
    await confirm(dialog)
    await screen.findByText(/2\sfiches fusionnées/)

    expect(merges(api)).toEqual([{ keptNovelId: 5, absorbedNovelId: 4 }])
  })

  it('says which sheets were merged when one is refused, and reads the list again', async () => {
    const answers = [{}, refusal('Fiche en cours de lecture.')]
    let novels = [slave]

    stubApi({
      [DUPLICATES]: () => ({ novels }),
      [MERGE]: () => {
        novels = [{ ...slave, works: slave.works.filter(({ novelId }) => novelId !== 2) }]

        return answers.shift() ?? null
      },
    })
    renderDuplicates()
    await confirm(await askToMerge(slave.title))

    expect(
      await screen.findByText(/Avec Chikari\s: NovelBin\. Encore à part\s: NovelFrance\. Fiche en cours de lecture\./),
    ).toBeInTheDocument()
    await vi.waitFor(() => {
      expect(screen.getByRole('row', { name: /^Shadow Slave/ })).toHaveTextContent('Chikari 48, NovelFrance 5')
    })
  })

  it('stays open with the reason when nothing could be merged', async () => {
    const api = stubApi({ [DUPLICATES]: { novels: [slave] }, [MERGE]: refusal('Une fiche a changé.') })

    renderDuplicates()

    const dialog = await askToMerge(slave.title)

    await confirm(dialog)

    expect(await within(dialog).findByRole('alert')).toHaveTextContent('Une fiche a changé.')
    expect(merges(api)).toHaveLength(1)
  })

  it('merges nothing once it is cancelled', async () => {
    const api = stubApi({ [DUPLICATES]: { novels: [slave] } })

    renderDuplicates()
    await userEvent.click(within(await askToMerge(slave.title)).getByRole('button', { name: 'Annuler' }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(merges(api)).toEqual([])
  })

  it('says that no novel is on several sheets', async () => {
    stubApi({ [DUPLICATES]: { novels: [] } })
    renderDuplicates()

    expect(await screen.findByText('Aucun roman en double.')).toBeInTheDocument()
  })

  it('says why the list cannot be read, and tries again', async () => {
    const answers = [refusal('Trop de demandes.'), { novels: [slave] }]

    stubApi({ [DUPLICATES]: () => answers.shift() ?? null })
    renderDuplicates()

    expect(await screen.findByRole('alert')).toHaveTextContent('Trop de demandes.')

    await userEvent.click(screen.getByRole('button', { name: 'Réessayer' }))

    expect(await screen.findByRole('link', { name: 'Shadow Slave' })).toBeInTheDocument()
  })
})
