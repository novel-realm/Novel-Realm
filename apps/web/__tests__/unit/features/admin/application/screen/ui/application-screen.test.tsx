import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApplicationScreen } from '@/features/admin/application'
import type { ApiResponse } from '@/lib/api/api.call'
import { askedUrls } from '../../../../../../support/asked-urls'
import { renderAdminPage } from '../../../../../../support/render-admin-page'
import { stubApi } from '../../../../../../support/stub-api'

type Application = ApiResponse<'/api/admin/insight/application', 'get'>

const application: Application = {
  latestVersion: '1.13.0',
  minimumVersion: '1.10.0',
  phones: 200,
  upToDate: 55,
  notificationsEnabled: 167,
  versions: [
    { version: '1.13.0', members: 0, activeMembers: 0, notificationsEnabled: 0, status: 'LATEST' },
    { version: '1.10.0', members: 150, activeMembers: 35, notificationsEnabled: 120, status: 'ACCEPTED' },
    { version: '1.9.4', members: 50, activeMembers: 0, notificationsEnabled: 47, status: 'BLOCKED' },
  ],
}

function stubApplication(answer: Application | Response = application) {
  return stubApi({ 'GET /api/admin/insight/application': answer })
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('ApplicationScreen', () => {
  it('tells which versions run, and how many phones take notifications', async () => {
    stubApplication()
    renderAdminPage(<ApplicationScreen />)

    const versions = await screen.findByRole('table', { name: 'Versions installées' })

    expect(screen.getByText('55')).toBeInTheDocument()
    expect(screen.getAllByText('sur 200 téléphones connus')).toHaveLength(2)
    expect(within(versions).getByRole('row', { name: /^1\.13\.0 0 0\s% — — À jour$/ })).toBeInTheDocument()
    expect(within(versions).getByRole('row', { name: /^1\.10\.0 150 75\s% 35 120 sur 150 Acceptée$/ })).toBeInTheDocument()
    expect(within(versions).getByRole('row', { name: /^1\.9\.4 50 25\s% — 47 sur 50 Bloquée$/ })).toBeInTheDocument()
  })

  it('sorts the versions by their numbers', async () => {
    stubApplication()
    renderAdminPage(<ApplicationScreen />)
    await userEvent.click(await screen.findByRole('button', { name: 'Version' }))

    const lines = within(screen.getByRole('table', { name: 'Versions installées' })).getAllByRole('row')

    expect(lines[1]).toHaveTextContent(/^1\.9\.4/)
    expect(lines[3]).toHaveTextContent(/^1\.13\.0/)
  })

  it('follows the group alone: the phones are those of today', async () => {
    const api = stubApplication()

    renderAdminPage(<ApplicationScreen />)
    await userEvent.click(await screen.findByRole('button', { name: /^Membres comptés/ }))
    await userEvent.click(screen.getByRole('menuitemradio', { name: 'Nous seulement' }))

    expect(askedUrls(api)).toEqual(['/api/admin/insight/application?group=ALL', '/api/admin/insight/application?group=TEAM'])
    expect(screen.queryByRole('button', { name: /^Période/ })).not.toBeInTheDocument()
  })

  it('claims nothing on a server that runs no release', async () => {
    stubApplication({ latestVersion: null, minimumVersion: null, phones: 0, upToDate: 0, notificationsEnabled: 0, versions: [] })
    renderAdminPage(<ApplicationScreen />)

    expect(await screen.findByText('Aucune sur ce serveur')).toBeInTheDocument()
    expect(screen.getByText('Aucune n’est bloquée')).toBeInTheDocument()
    expect(screen.getAllByText('—')).toHaveLength(3)
    expect(screen.getByText('Aucun téléphone connu.')).toBeInTheDocument()
  })

  it('gives the reason of a failure', async () => {
    stubApplication(Response.json({ message: 'Le serveur redémarre.' }, { status: 503 }))
    renderAdminPage(<ApplicationScreen />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Le serveur redémarre.')
  })
})
