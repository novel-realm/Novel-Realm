import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { MembersScreen } from '@/features/admin/members'
import { paths } from '@/lib/routing/paths.constants'
import { memberWith, period } from '../../../../../../support/admin-members'
import { askedUrls } from '../../../../../../support/asked-urls'
import { renderAdminRoute } from '../../../../../../support/render-admin-route'
import { stubApi } from '../../../../../../support/stub-api'

const members = [
  memberWith({ id: 1, pseudo: 'Nightwolf' }),
  memberWith({ id: 2, pseudo: 'Embercrow', status: 'PAUSED' }),
  memberWith({ id: 3, pseudo: 'Silentreader', status: 'NEW', opened: false }),
]

function renderMembers(state?: object) {
  return renderAdminRoute({ path: paths.admin.members, at: { pathname: paths.admin.members, state }, page: <MembersScreen /> })
}

const listed = () =>
  within(screen.getByRole('table', { name: 'Membres' }))
    .getAllByRole('link')
    .map((link) => link.textContent)

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('MembersScreen', () => {
  it('narrows the list to a segment, then to the words typed', async () => {
    stubApi({ 'GET /api/admin/insight/members': { period, members } })
    renderMembers()

    expect(await screen.findByRole('button', { name: 'Tous3' })).toHaveAttribute('aria-pressed', 'true')
    expect(listed()).toEqual(['Nightwolf', 'Embercrow', 'Silentreader'])

    await userEvent.click(screen.getByRole('button', { name: 'En pause1' }))
    expect(listed()).toEqual(['Embercrow'])

    await userEvent.type(screen.getByRole('searchbox', { name: 'Chercher un pseudo' }), 'night')
    expect(screen.getByText('Aucun membre pour ces filtres.')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Tous3' }))
    expect(listed()).toEqual(['Nightwolf'])
  })

  it('opens on the segment a link gives', async () => {
    stubApi({ 'GET /api/admin/insight/members': { period, members } })
    renderMembers({ segment: 'unread' })

    expect(await screen.findByRole('button', { name: 'Jamais lu1' })).toHaveAttribute('aria-pressed', 'true')
    expect(listed()).toEqual(['Silentreader'])
  })

  it('asks the API again for another period and another group', async () => {
    const api = stubApi({ 'GET /api/admin/insight/members': { period, members } })

    renderMembers()
    await screen.findByRole('table')
    await userEvent.click(screen.getByRole('button', { name: /^Période/ }))
    await userEvent.click(screen.getByRole('menuitemradio', { name: '7 derniers jours' }))
    await userEvent.click(screen.getByRole('button', { name: /^Membres comptés/ }))
    await userEvent.click(screen.getByRole('menuitemradio', { name: 'Sans nous' }))

    expect(askedUrls(api)).toEqual([
      '/api/admin/insight/members?days=28&group=ALL',
      '/api/admin/insight/members?days=7&group=ALL',
      '/api/admin/insight/members?days=7&group=MEMBERS',
    ])
  })

  it('says why the list is not there and reads it again on demand', async () => {
    let isDown = true

    stubApi({
      'GET /api/admin/insight/members': () =>
        isDown ? Response.json({ message: 'Le serveur redémarre.' }, { status: 503 }) : { period, members },
    })
    renderMembers()

    expect(await screen.findByRole('alert')).toHaveTextContent('Le serveur redémarre.')

    isDown = false
    await userEvent.click(screen.getByRole('button', { name: 'Réessayer' }))

    expect(await screen.findByRole('table', { name: 'Membres' })).toBeInTheDocument()
  })
})
