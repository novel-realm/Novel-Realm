import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { OverviewScreen } from '@/features/admin/overview'
import type { ApiResponse } from '@/lib/api/api.call'
import { askedUrls } from '../../../../../../support/asked-urls'
import { renderAdminPage } from '../../../../../../support/render-admin-page'
import { stubApi } from '../../../../../../support/stub-api'

type Overview = ApiResponse<'/api/admin/insight/overview', 'get'>

const period = { from: '2026-12-22', to: '2026-12-24', days: 28 }

const metric = { previousTotal: 99, daily: [40, 50, 30], previousDaily: [30, 35, 34], trackedSince: '2026-11-01' }

const newcomer = { joinedAt: new Date().toISOString(), firstNovelTitle: null, firstSource: null, finishedChapters: 0, readingTimeMs: 0 }

const overview: Overview = {
  period,
  metrics: [
    { ...metric, kind: 'READERS', total: 119 },
    { ...metric, kind: 'READING_TIME', total: 7_200_000 },
  ],
  todo: { reports: 6, duplicatedNovels: 0, unopenedMembers: 21 },
  firstSteps: { joined: 68, opened: 47, finished: 41, readTwoDays: 38, keptNovel: 34 },
  newestMembers: [
    {
      ...newcomer,
      id: 12,
      pseudo: 'Sablemoss',
      firstNovelTitle: 'Shadow Slave',
      firstSource: 'chikari',
      finishedChapters: 14,
      readingTimeMs: 840_000,
    },
    { ...newcomer, id: 11, pseudo: 'Silentreader' },
    { ...newcomer, id: 10, pseudo: 'Nightchapter', firstSource: 'royalroad' },
  ],
  languages: [
    { language: 'fr', activeMembers: 30, newMembers: 4, readers: 20, readingTimeMs: 72_000_000, finishedChapters: 90, messages: 7 },
    { language: null, activeMembers: 10, newMembers: 0, readers: 0, readingTimeMs: 0, finishedChapters: 0, messages: 0 },
  ],
}

const nothing: Overview = {
  period,
  metrics: [{ kind: 'READERS', total: 0, previousTotal: null, daily: [0, 0, 0], previousDaily: [], trackedSince: null }],
  todo: { reports: 0, duplicatedNovels: 0, unopenedMembers: 0 },
  firstSteps: { joined: 0, opened: 0, finished: 0, readTwoDays: 0, keptNovel: 0 },
  newestMembers: [],
  languages: [],
}

function stubOverview(answer: Overview | Response = overview) {
  return stubApi({
    'GET /api/admin/insight/overview': answer,
    'GET /api/admin/insight/novels': { period, readers: 0, novels: [] },
    'GET /api/admin/insight/sources': { period, readers: 0, sources: [] },
    'GET /api/admin/insight/chapters': { period, chapters: [] },
    'GET /api/admin/insight/members': { period, members: [] },
    'GET /api/admin/insight/messages': { messages: [], total: 0 },
  })
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('OverviewScreen', () => {
  it('shows the figures and draws the one that is chosen', async () => {
    stubOverview()
    renderAdminPage(<OverviewScreen />)

    expect(await screen.findByRole('button', { name: /Lecteurs\s*119\s*\+20\s%\s*contre 99/ })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('img', { name: 'Lecteurs par jour, sur 28 jours' })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: /^Temps lu/ }))

    expect(screen.getByRole('img', { name: 'Temps lu par jour, sur 28 jours' })).toBeInTheDocument()
  })

  it('lists what waits, each line leading to its page, without the lines that have nothing', async () => {
    stubOverview()
    renderAdminPage(<OverviewScreen />)

    const todo = await screen.findByRole('table', { name: 'À faire' })

    expect(within(todo).getAllByRole('row')).toHaveLength(2)
    expect(within(todo).getByRole('row', { name: 'Signalements à traiter 6' })).toBeInTheDocument()
    expect(within(todo).getByRole('link', { name: 'Signalements à traiter' })).toHaveAttribute('href', '/admin/moderation')
    expect(within(todo).getByRole('link', { name: 'Nouveaux qui n’ont rien ouvert' })).toHaveAttribute('href', '/admin/membres')
  })

  it('tells how far the newcomers went, as a share of all of them', async () => {
    stubOverview()
    renderAdminPage(<OverviewScreen />)

    const steps = await screen.findByRole('table', { name: 'Premiers pas des nouveaux' })

    expect(within(steps).getByRole('row', { name: /Compte créé 68 100\s%/ })).toBeInTheDocument()
    expect(within(steps).getByRole('row', { name: /Un roman gardé 34 50\s%/ })).toBeInTheDocument()
  })

  it('tells a hidden title from a member who opened nothing', async () => {
    stubOverview()
    renderAdminPage(<OverviewScreen />)

    const newest = await screen.findByRole('table', { name: 'Derniers inscrits' })

    expect(within(newest).getByRole('row', { name: /Sablemoss Aujourd’hui Shadow Slave Chikari 14 14\smin/ })).toBeInTheDocument()
    expect(within(newest).getByRole('row', { name: 'Silentreader Aujourd’hui Rien ouvert — — —' })).toBeInTheDocument()
    expect(within(newest).getByRole('row', { name: 'Nightchapter Aujourd’hui Titre caché Royal Road — —' })).toBeInTheDocument()
    expect(within(newest).getByRole('link', { name: 'Sablemoss' })).toHaveAttribute('href', '/admin/membres/12')
  })

  it('reads a table once its tab shows', async () => {
    const api = stubOverview()

    renderAdminPage(<OverviewScreen />)
    await screen.findByRole('link', { name: 'Tous les romans' })

    expect(askedUrls(api)).toContain('/api/admin/insight/novels?days=28&group=ALL')
    expect(askedUrls(api).join()).not.toMatch(/sources|chapters|members/)

    await userEvent.click(screen.getByRole('button', { name: 'Sources' }))
    await userEvent.click(screen.getByRole('button', { name: 'Chapitres commentés' }))
    await userEvent.click(screen.getByRole('button', { name: 'Membres' }))

    expect(screen.getByRole('link', { name: 'Tous les membres' })).toHaveAttribute('href', '/admin/membres')
    expect(askedUrls(api)).toEqual(
      expect.arrayContaining([
        '/api/admin/insight/sources?days=28&group=ALL',
        '/api/admin/insight/chapters?days=28&group=ALL',
        '/api/admin/insight/members?days=28&group=ALL',
      ]),
    )
  })

  it('compares the languages of the members', async () => {
    stubOverview()
    renderAdminPage(<OverviewScreen />)
    await userEvent.click(await screen.findByRole('button', { name: 'Langues' }))

    const languages = screen.getByRole('table', { name: 'Langues' })

    expect(within(languages).getByRole('row', { name: /Français 30 75\s% 4 20 20\sh\s00 1\sh\s00 90 7/ })).toBeInTheDocument()
    expect(within(languages).getByRole('row', { name: /Inconnue 10 25\s% — — — — — —/ })).toBeInTheDocument()

    await userEvent.click(within(languages).getByRole('button', { name: 'Langue' }))
    await userEvent.click(within(languages).getByRole('button', { name: 'Langue' }))

    expect(within(languages).getAllByRole('row')[1]).toHaveTextContent('Inconnue')
  })

  it('asks again for the period and the members chosen', async () => {
    const api = stubOverview()

    renderAdminPage(<OverviewScreen />)
    await screen.findByRole('table', { name: 'À faire' })
    await userEvent.click(screen.getByRole('button', { name: /^Période/ }))
    await userEvent.click(screen.getByRole('menuitemradio', { name: '7 derniers jours' }))
    await userEvent.click(screen.getByRole('button', { name: /^Membres comptés/ }))
    await userEvent.click(screen.getByRole('menuitemradio', { name: 'Sans nous' }))

    expect(askedUrls(api)).toEqual(
      expect.arrayContaining([
        '/api/admin/insight/overview?days=7&group=MEMBERS',
        '/api/admin/insight/novels?days=7&group=MEMBERS',
        '/api/admin/insight/messages?days=7&group=MEMBERS&size=6',
      ]),
    )
  })

  it('says so when nothing happened in the period', async () => {
    stubOverview(nothing)
    renderAdminPage(<OverviewScreen />)

    expect(await screen.findByText('Rien à faire.')).toBeInTheDocument()
    expect(screen.getAllByText('Personne sur la période.')).toHaveLength(2)

    await userEvent.click(screen.getByRole('button', { name: 'Langues' }))

    expect(screen.getAllByText('Personne sur la période.')).toHaveLength(3)
  })

  it('gives the reason of a failure and tries again', async () => {
    const api = stubOverview(Response.json({ message: 'Le serveur redémarre.' }, { status: 503 }))

    renderAdminPage(<OverviewScreen />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Le serveur redémarre.')

    await userEvent.click(screen.getByRole('button', { name: 'Réessayer' }))

    expect(askedUrls(api)).toEqual(['/api/admin/insight/overview?days=28&group=ALL', '/api/admin/insight/overview?days=28&group=ALL'])
  })
})
