import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { RetentionScreen } from '@/features/admin/retention'
import type { ApiResponse } from '@/lib/api/api.call'
import { askedUrls } from '../../../../../../support/asked-urls'
import { renderAdminPage } from '../../../../../../support/render-admin-page'
import { stubApi } from '../../../../../../support/stub-api'

type Retention = ApiResponse<'/api/admin/insight/retention', 'get'>
type Group = Retention['firstNovels'][number]

function group(label: string | null, members: number, afterAWeek: number | null): Group {
  return {
    label,
    members,
    finishedShare: 0.8,
    keptShare: 0.4,
    marks: [
      { day: 1, share: 0.9, members },
      { day: 7, share: afterAWeek, members },
      { day: 30, share: null, members: 0 },
    ],
  }
}

const retention: Retention = {
  period: { from: '2026-11-27', to: '2026-12-24', days: 28 },
  marks: [
    { day: 1, share: 0.73, members: 233 },
    { day: 7, share: 0.55, members: 1 },
    { day: 30, share: null, members: 0 },
  ],
  unopened: 21,
  curve: [1, 0.75, 0.7, 0.66, 0.62, 0.6, 0.58, 0.55],
  firstSteps: { joined: 68, opened: 47, finished: 41, readTwoDays: 38, keptNovel: 34 },
  weeks: [
    {
      weekStart: '2026-12-21',
      members: 11,
      marks: [
        { day: 1, share: 0.5, members: 11 },
        { day: 2, share: null, members: 2 },
      ],
    },
    {
      weekStart: '2026-12-14',
      members: 18,
      marks: [
        { day: 1, share: 0.67, members: 18 },
        { day: 2, share: 0.56, members: 18 },
      ],
    },
  ],
  firstNovels: [group('Shadow Slave', 44, 0.3), group('Kill the Sun', 9, null), group(null, 6, 0), group('Shadow Slave', 2, 0.5)],
  firstSources: [group('royalroad', 20, 0.4), group(null, 6, 0)],
  languages: [group('fr', 41, 0.5), group(null, 3, null)],
}

const nobody: Retention = {
  ...retention,
  unopened: 0,
  curve: [1, 0.75, 0.7],
  firstSteps: { joined: 0, opened: 0, finished: 0, readTwoDays: 0, keptNovel: 0 },
  weeks: [],
  firstNovels: [],
}

function stubRetention(answer: Retention | Response = retention) {
  return stubApi({ 'GET /api/admin/insight/retention': answer })
}

const firstCells = (table: HTMLElement) =>
  within(table)
    .getAllByRole('row')
    .slice(1)
    .map((row) => within(row).getAllByRole('cell')[0]?.textContent)

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('RetentionScreen', () => {
  it('tells who is still there and who opened nothing', async () => {
    stubRetention()
    renderAdminPage(<RetentionScreen />)

    expect(await screen.findByText('Encore là après 1 jour')).toBeInTheDocument()
    expect(screen.getByText('73 %')).toBeInTheDocument()
    expect(screen.getByText('sur 233 inscrits')).toBeInTheDocument()
    expect(screen.getByText('sur 1 inscrit')).toBeInTheDocument()
    expect(screen.getByText('Trop tôt pour le savoir')).toBeInTheDocument()
    expect(screen.getByText('31 %')).toBeInTheDocument()
    expect(screen.getByText('sur 68 inscrits, 28 derniers jours')).toBeInTheDocument()
  })

  it('draws who stays day after day, and names the day under the cursor', async () => {
    stubRetention()
    renderAdminPage(<RetentionScreen />)

    const curve = await screen.findByRole('img', { name: 'Part des membres encore là, par jour après l’inscription' })

    curve.focus()
    await userEvent.keyboard('{ArrowRight}')

    expect(await screen.findByText('Inscription')).toBeInTheDocument()

    await userEvent.keyboard('{ArrowRight}{ArrowRight}')

    expect(screen.getByText('2 jours après l’inscription')).toBeInTheDocument()
  })

  it('leaves a share empty in the weeks that are too recent', async () => {
    stubRetention()
    renderAdminPage(<RetentionScreen />)

    const weeks = await screen.findByRole('table', { name: 'Inscrits encore là, par semaine' })
    const lines = within(weeks).getAllByRole('row')

    expect(lines[0]).toHaveTextContent('Semaine duInscritsJ1J2')
    expect(within(weeks).getByRole('row', { name: /^14 déc\. 18 67\s% 56\s%$/ })).toBeInTheDocument()
    expect(within(weeks).getByRole('row', { name: /^21 déc\. 11 50\s%$/ })).toBeInTheDocument()
  })

  it('compares first novels, two of the same title apart, and sorts an unknown share last', async () => {
    stubRetention()
    renderAdminPage(<RetentionScreen />)
    await userEvent.click(await screen.findByRole('button', { name: 'Par premier roman' }))

    const novels = screen.getByRole('table', { name: 'Premier roman' })

    expect(firstCells(novels)).toEqual(['Shadow Slave', 'Kill the Sun', 'Rien ouvert', 'Shadow Slave'])

    await userEvent.click(within(novels).getByRole('button', { name: /^Après 7\sjours/ }))

    expect(firstCells(novels)).toEqual(['Shadow Slave', 'Shadow Slave', 'Rien ouvert', 'Kill the Sun'])
    expect(within(novels).getByRole('row', { name: /^Kill the Sun 9 80\s% 40\s% 90\s% — —$/ })).toBeInTheDocument()
  })

  it('names the sources and the languages', async () => {
    stubRetention()
    renderAdminPage(<RetentionScreen />)
    await userEvent.click(await screen.findByRole('button', { name: 'Par source' }))

    expect(firstCells(screen.getByRole('table', { name: 'Première source' }))).toEqual(['Royal Road', 'Rien ouvert'])

    await userEvent.click(screen.getByRole('button', { name: 'Par langue' }))

    expect(firstCells(screen.getByRole('table', { name: 'Langue' }))).toEqual(['Français', 'Inconnue'])
  })

  it('waits for a week before it draws, and says so when nobody joined', async () => {
    stubRetention(nobody)
    renderAdminPage(<RetentionScreen />)

    expect(await screen.findByText(/^La courbe commence quand une semaine est passée/)).toBeInTheDocument()
    expect(screen.queryByRole('img')).not.toBeInTheDocument()
    expect(screen.getByText('sur 0 inscrit, 28 derniers jours')).toBeInTheDocument()
    expect(screen.getByText('Personne sur la période.')).toBeInTheDocument()
    expect(screen.getByText('Personne ne s’est encore inscrit.')).toBeInTheDocument()
  })

  it('asks again for the period chosen', async () => {
    const api = stubRetention()

    renderAdminPage(<RetentionScreen />)
    await userEvent.click(await screen.findByRole('button', { name: /^Période/ }))
    await userEvent.click(screen.getByRole('menuitemradio', { name: '90 derniers jours' }))

    expect(askedUrls(api)).toEqual(['/api/admin/insight/retention?days=28&group=ALL', '/api/admin/insight/retention?days=90&group=ALL'])
  })

  it('gives the reason of a failure', async () => {
    stubRetention(Response.json({ message: 'Le serveur redémarre.' }, { status: 503 }))
    renderAdminPage(<RetentionScreen />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Le serveur redémarre.')
  })
})
