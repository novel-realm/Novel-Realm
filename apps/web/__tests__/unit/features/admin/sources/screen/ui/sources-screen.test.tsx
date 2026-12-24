import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { SourcesScreen } from '@/features/admin/sources'
import type { SourceInsightResponse } from '@/lib/api/schema'
import { askedUrls } from '../../../../../../support/asked-urls'
import { metricAnswer, novelAnswer, PERIOD, sourceAnswer } from '../../../../../../support/reading-answers'
import { renderAdminRoute } from '../../../../../../support/render-admin-route'
import { stubApi } from '../../../../../../support/stub-api'

const HOUR_MS = 3_600_000

const chikari = sourceAnswer('chikari', {
  readers: metricAnswer({ total: 82, previousTotal: 63 }),
  readingTimeMs: 633 * HOUR_MS,
  finishedChapters: 5075,
  novelsRead: 13,
  libraryNovels: 119,
  catalogueNovels: 1204,
  addedLastWeek: 46,
  lastAddedAt: new Date().toISOString(),
})

const royalroad = sourceAnswer('royalroad', {
  languages: ['en', 'fr'],
  readers: metricAnswer({ total: 5, previousTotal: 10 }),
  novelsRead: 2,
  catalogueNovels: 9000,
})

const others = ['novelbin', 'novelfrance', 'wattpad', 'archiveofourown', 'lightnovelworld'].map((source) => sourceAnswer(source))

function stubSources(sources: readonly SourceInsightResponse[] = [chikari, royalroad, ...others]) {
  return stubApi({
    'GET /api/admin/insight/sources': { period: PERIOD, readers: 100, sources },
    'GET /api/admin/insight/novels': { period: PERIOD, readers: 5, novels: [novelAnswer({ title: 'Mother of Learning', novelId: 7 })] },
    'GET /api/admin/insight/members': { period: PERIOD, members: [] },
  })
}

const renderSources = (at = '/admin/sources') => renderAdminRoute({ path: '/admin/sources/:source?', at, page: <SourcesScreen /> })

const table = (name: string) => screen.findByRole('table', { name })

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('SourcesScreen', () => {
  it('compares the six most read sources, and lists them all', async () => {
    stubSources()
    renderSources()

    const sources = await table('Sources')

    expect(screen.getByRole('button', { name: /^Chikari\s*82\slecteurs\s*\+30\s%\s*contre 63/ })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: /^Archive of Our Own/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^Lightnovelworld/ })).not.toBeInTheDocument()
    expect(within(sources).getAllByRole('row')).toHaveLength(8)
    expect(
      within(sources).getByRole('row', { name: /Chikari Anglais 82 82\s% \+30\s% 633\sh 5\s075 13 119 1\s204 46 Aujourd’hui/ }),
    ).toBeInTheDocument()
    expect(within(sources).getByRole('row', { name: /Royal Road Anglais, français 5 5\s% −50\s% — — 2 — 9\s000 — —/ })).toBeInTheDocument()
  })

  it('draws the source that is chosen, and reads its novels and its readers once asked', async () => {
    const api = stubSources()

    renderSources()
    await userEvent.click(await screen.findByRole('button', { name: /^Royal Road/ }))

    expect(screen.getByRole('img', { name: 'Lecteurs par jour sur Royal Road, sur 28 jours' })).toBeInTheDocument()
    expect(askedUrls(api)).toEqual(['/api/admin/insight/sources?days=28&group=ALL'])

    await userEvent.click(screen.getByRole('button', { name: /^Romans lus sur Royal Road\s*2$/ }))
    expect(within(await table('Romans lus')).getByRole('link', { name: 'Mother of Learning' })).toHaveAttribute('href', '/admin/romans/7')

    await userEvent.click(screen.getByRole('button', { name: /^Lecteurs de Royal Road\s*5$/ }))
    await vi.waitFor(() => {
      expect(askedUrls(api)).toEqual([
        '/api/admin/insight/sources?days=28&group=ALL',
        '/api/admin/insight/novels?days=28&group=ALL&source=royalroad',
        '/api/admin/insight/members?days=28&group=ALL&source=royalroad',
      ])
    })
  })

  it('opens what is read on the source its address names', async () => {
    stubSources()
    renderSources('/admin/sources/royalroad')

    expect(await screen.findByRole('button', { name: /^Romans lus sur Royal Road/ })).toHaveAttribute('aria-pressed', 'true')
    expect(await table('Romans lus')).toBeInTheDocument()
  })

  it('opens a source from its row', async () => {
    stubSources()
    renderSources()
    await userEvent.click(within(await table('Sources')).getByRole('link', { name: 'Royal Road' }))

    expect(await screen.findByRole('button', { name: /^Romans lus sur Royal Road/ })).toHaveAttribute('aria-pressed', 'true')
  })

  it('sorts the sources by what they hold', async () => {
    stubSources()
    renderSources()

    const sources = await table('Sources')

    await userEvent.click(within(sources).getByRole('button', { name: 'Au catalogue' }))

    expect(
      within(sources)
        .getAllByRole('link')
        .slice(0, 2)
        .map(({ textContent }) => textContent),
    ).toEqual(['Royal Road', 'Chikari'])
  })

  it('asks for another period', async () => {
    const api = stubSources()

    renderSources()
    await table('Sources')
    await userEvent.click(screen.getByRole('button', { name: /derniers jours$/ }))
    await userEvent.click(await screen.findByRole('menuitemradio', { name: '7 derniers jours' }))
    await vi.waitFor(() => {
      expect(askedUrls(api)).toContain('/api/admin/insight/sources?days=7&group=ALL')
    })
  })

  it('says that no source is known', async () => {
    stubSources([])
    renderSources()

    expect(await screen.findByText('Aucune source.')).toBeInTheDocument()
  })

  it('says why the sources cannot be read', async () => {
    stubApi({ 'GET /api/admin/insight/sources': Response.json({ message: 'Serveur en maintenance.' }, { status: 503 }) })
    renderSources()

    expect(await screen.findByRole('alert')).toHaveTextContent('Serveur en maintenance.')
  })
})
