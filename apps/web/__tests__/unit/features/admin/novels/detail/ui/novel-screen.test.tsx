import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { NovelScreen } from '@/features/admin/novels'
import type { NovelInsightDetailResponse, NovelSheetResponse } from '@/lib/api/schema'
import { askedUrls } from '../../../../../../support/asked-urls'
import { metricAnswer, PERIOD, sheetAnswer } from '../../../../../../support/reading-answers'
import { renderAdminRoute } from '../../../../../../support/render-admin-route'
import { stubApi } from '../../../../../../support/stub-api'

const NOVEL = 'GET /api/admin/insight/novels/100'
const HOUR_MS = 3_600_000

const today = new Date().toISOString()

const chapter = {
  novelId: 100,
  novelTitle: 'Shadow Slave',
  chapterId: 9001,
  chapter: 214,
  passageComments: 14,
  chapterComments: 2,
  reactions: 44,
  quotes: 0,
  spoilers: 1,
  members: 12,
  lastAt: today,
}

const reader = {
  memberId: 500,
  pseudo: 'Embercrow',
  source: 'chikari',
  chapter: 1425,
  readingTimeMs: 95 * HOUR_MS,
  readingDays: 61,
  comments: 15,
  kept: true,
  lastReadAt: today,
}

const chikari: NovelSheetResponse = {
  novelId: 100,
  source: 'chikari',
  language: 'en',
  readers: 48,
  comments: 130,
  reviews: 8,
  current: true,
}

const novelbin: NovelSheetResponse = { ...chikari, novelId: 201, source: 'novelbin', readers: 12, comments: 0, reviews: 1, current: false }

const slave: NovelInsightDetailResponse = {
  period: PERIOD,
  novelId: 100,
  title: 'Shadow Slave',
  author: 'GuiltyThree',
  chapters: 2850,
  rating: 4.8,
  openedMembers: 20,
  libraryMembers: 46,
  metrics: [
    metricAnswer({ total: 38, previousTotal: 27 }),
    metricAnswer({ kind: 'READING_TIME', total: 278 * HOUR_MS, previousTotal: 223 * HOUR_MS }),
    metricAnswer({ kind: 'MESSAGES', total: 59, previousTotal: 60 }),
  ],
  steps: [
    { fromChapter: 1, toChapter: 10, members: 12, stillReading: 3, stopped: 9 },
    { fromChapter: 11, toChapter: 2850, members: 0, stillReading: 0, stopped: 0 },
  ],
  commentedChapters: [chapter, { ...chapter, chapterId: 9002, chapter: 0, passageComments: 1, chapterComments: 0 }],
  readers: [
    reader,
    {
      ...reader,
      memberId: 501,
      pseudo: 'Arcadia',
      chapter: 0,
      readingTimeMs: 0,
      readingDays: 0,
      comments: 0,
      kept: false,
      lastReadAt: null,
    },
  ],
  reviews: [
    { reviewId: 1, memberId: 500, pseudo: 'Embercrow', rating: 4, body: 'Un début lent.', chapter: 1230, spoiler: false, writtenAt: today },
    { reviewId: 2, memberId: 501, pseudo: 'Arcadia', rating: 5, body: null, chapter: null, spoiler: false, writtenAt: today },
  ],
  sheets: [chikari, novelbin],
}

const duplicates = {
  novels: [
    {
      title: 'Shadow Slave',
      sameAuthor: true,
      works: [sheetAnswer(201, 'novelbin', { readers: 12, comments: 3 }), sheetAnswer(100, 'chikari', { readers: 48 })],
    },
  ],
}

const renderNovel = (at = '/admin/romans/100') => renderAdminRoute({ path: '/admin/romans/:id', at, page: <NovelScreen /> })

const openTab = async (name: RegExp) => {
  const tabs = await screen.findByRole('group', { name: 'Ce que l’on sait de ses lecteurs' })

  await userEvent.click(within(tabs).getByRole('button', { name }))
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('NovelScreen', () => {
  it('shows the facts and the figures of the period, and draws the one that is chosen', async () => {
    stubApi({ [NOVEL]: slave })
    renderNovel()

    expect(await screen.findByRole('heading', { name: /Shadow Slave$/ })).toBeInTheDocument()
    expect(screen.getByText('4,8 sur 5')).toBeInTheDocument()
    expect(screen.getByText('Chikari, NovelBin')).toBeInTheDocument()
    expect(screen.getByText('2, à fusionner')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: /^Commentaires\s*59/ }))

    expect(screen.getByRole('img', { name: 'Commentaires par jour, sur 28 jours' })).toBeInTheDocument()
  })

  it('tells where its readers are, and how many stopped there', async () => {
    stubApi({ [NOVEL]: slave })
    renderNovel()

    expect(await screen.findByRole('row', { name: /1 à 10 12 60\s% 3 9 75\s%/ })).toBeInTheDocument()
    expect(screen.getByRole('row', { name: /11 à 2\s850 0 0\s% — — —/ })).toBeInTheDocument()
    expect(screen.getByText(/pas ouvert depuis 14\sjours/)).toBeInTheDocument()
  })

  it('lists the chapters people comment, the readers and the reviews', async () => {
    stubApi({ [NOVEL]: slave })
    renderNovel()

    await openTab(/^Chapitres commentés\s*2$/)
    expect(screen.getByRole('row', { name: /^214 16 14 2 44 — 1 12 Aujourd’hui/ })).toBeInTheDocument()
    expect(screen.queryByRole('columnheader', { name: 'Roman' })).not.toBeInTheDocument()

    await openTab(/^Lecteurs\s*2$/)
    expect(screen.getByRole('row', { name: /Embercrow Chikari 1\s425 50\s% 95\sh\s00 61 15 Oui Aujourd’hui/ })).toBeInTheDocument()
    expect(screen.getByRole('row', { name: /Arcadia Chikari — — — — — Non/ })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Embercrow' })).toHaveAttribute('href', '/admin/membres/500')

    await openTab(/^Avis\s*2$/)
    expect(screen.getByRole('row', { name: /Aujourd’hui Embercrow 4 sur 5 Un début lent\. ch\.\s1\s230/ })).toBeInTheDocument()
    expect(screen.getByRole('row', { name: /Aujourd’hui Arcadia 5 sur 5 — —/ })).toBeInTheDocument()
  })

  it('merges its sheets and moves to the one that is kept', async () => {
    const api = stubApi({
      [NOVEL]: slave,
      'GET /api/admin/insight/novels/201': { ...slave, novelId: 201, title: 'Shadow Slave, réuni', sheets: [novelbin] },
      'GET /api/admin/works/duplicates': duplicates,
      'POST /api/admin/works/merge': {},
    })

    renderNovel()
    await openTab(/^Fiches\s*2$/)

    expect(screen.getByRole('row', { name: /NovelBin Anglais 12 Aucun 1/ })).toBeInTheDocument()

    await userEvent.click(await screen.findByRole('button', { name: 'Fusionner Shadow Slave' }))
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Fusionner' }))

    expect(await screen.findByRole('heading', { name: /Shadow Slave, réuni$/ })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent(/2\sfiches fusionnées/)
    expect(api.mock.calls.find(([, init]) => init?.method === 'POST')?.[1]?.body).toBe('{"keptNovelId":201,"absorbedNovelId":100}')
  })

  it('stays on its page when it is the sheet that is kept', async () => {
    stubApi({ [NOVEL]: slave, 'GET /api/admin/works/duplicates': duplicates, 'POST /api/admin/works/merge': {} })
    renderNovel()
    await openTab(/^Fiches/)
    await userEvent.click(await screen.findByRole('button', { name: 'Fusionner Shadow Slave' }))
    await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Fiche à garder' }), '100')
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Fusionner' }))

    expect(await screen.findByText(/2\sfiches fusionnées/)).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: /Shadow Slave$/ })).toBeInTheDocument()
  })

  it('says why the sheets cannot be merged', async () => {
    stubApi({ [NOVEL]: slave, 'GET /api/admin/works/duplicates': Response.json({ message: 'Lecture refusée.' }, { status: 403 }) })
    renderNovel()
    await openTab(/^Fiches/)

    expect(await screen.findByText('Lecture refusée.')).toBeInTheDocument()
  })

  it('lists the sources of a novel that has one sheet, with nothing to merge', async () => {
    stubApi({ [NOVEL]: { ...slave, sheets: [chikari, { ...novelbin, novelId: 100 }] } })
    renderNovel()
    await openTab(/^Sources\s*2$/)

    expect(screen.getByRole('row', { name: /^Chikari Anglais 48/ })).toBeInTheDocument()
    expect(screen.queryByRole('columnheader', { name: 'Commentaires' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^Fusionner/ })).not.toBeInTheDocument()
  })

  it('says of each list that it is empty', async () => {
    stubApi({
      [NOVEL]: { ...slave, author: '', rating: null, steps: [], commentedChapters: [], readers: [], reviews: [], sheets: [] },
    })
    renderNovel()
    await openTab(/^Chapitres commentés\s*0$/)
    expect(screen.getByText('Personne n’a commenté sur la période.')).toBeInTheDocument()

    await openTab(/^Lecteurs\s*0$/)
    expect(screen.getByText('Personne ne l’a encore ouvert, ou leur profil est privé.')).toBeInTheDocument()

    await openTab(/^Sources\s*0$/)
    expect(screen.getByText('Aucune source ne le propose.')).toBeInTheDocument()
  })

  it.each(['/admin/romans/abc', '/admin/romans/0'])('asks nothing for %s, and gives the way back', (address) => {
    const api = stubApi({})

    renderNovel(address)

    expect(screen.getByText(/Ce roman n’existe pas/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Voir tous les romans' })).toHaveAttribute('href', '/admin/romans')
    expect(askedUrls(api)).toEqual([])
  })

  it('says that a novel is not there when the API does not know it', async () => {
    stubApi({})
    renderNovel('/admin/romans/999')

    expect(await screen.findByText(/Ce roman n’existe pas/)).toBeInTheDocument()
  })

  it('says why a novel cannot be read', async () => {
    stubApi({ [NOVEL]: Response.json({ message: 'Serveur en maintenance.' }, { status: 503 }) })
    renderNovel()

    expect(await screen.findByRole('alert')).toHaveTextContent('Serveur en maintenance.')
  })
})
