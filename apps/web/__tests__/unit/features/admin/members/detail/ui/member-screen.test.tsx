import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { MemberScreen } from '@/features/admin/members'
import { paths } from '@/lib/routing/paths.constants'
import { memberDetailWith, memberWith } from '../../../../../../support/admin-members'
import { askedUrls } from '../../../../../../support/asked-urls'
import { renderAdminRoute } from '../../../../../../support/render-admin-route'
import { stubApi, type StubAnswers } from '../../../../../../support/stub-api'

const noAction = { 'GET /api/admin/moderation/actions': { actions: [], total: 0 } }

const renderMember = (id = '120') =>
  renderAdminRoute({ path: paths.admin.member(':id'), at: `/admin/membres/${id}`, page: <MemberScreen /> })

function stubMember(changes: Parameters<typeof memberDetailWith>[0], others: StubAnswers = {}) {
  return stubApi({ 'GET /api/admin/insight/members/120': memberDetailWith(changes), ...noAction, ...others })
}

/** The facts at the top of the page, by their names. */
function facts() {
  const values = screen.getAllByRole('definition')

  return Object.fromEntries(screen.getAllByRole('term').map((term, index) => [term.textContent, values[index]?.textContent]))
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('MemberScreen', () => {
  it('shows who the member is and their figures', async () => {
    const reading = { total: 3_600_000, previousTotal: null, daily: [60_000], previousDaily: [], trackedSince: '2026-12-22' }

    stubMember({ metrics: [{ ...reading, kind: 'READING_TIME' }] })
    renderMember()

    expect(await screen.findByRole('heading', { name: /Moonquill$/ })).toBeInTheDocument()
    expect(facts()).toMatchObject({ Statut: 'Actif', Sources: 'Chikari, Royal Road', Langue: 'Français', Notifications: 'Activées' })
    expect(screen.getByRole('button', { name: /^Temps lu/ })).toHaveTextContent('Depuis le 22 déc.')
  })

  it('says what is unknown of a member who gave nothing', async () => {
    stubMember({
      member: memberWith({ appVersion: null, privateProfile: true }),
      language: null,
      sources: [],
      notificationsEnabled: null,
    })
    renderMember()

    await screen.findByRole('heading', { name: /Moonquill$/ })
    expect(facts()).toMatchObject({
      Version: 'Inconnue',
      Langue: 'Inconnue',
      Sources: 'Aucune',
      Notifications: 'Aucun téléphone',
      Profil: 'Privé',
    })
  })

  it('reads the member again for another period', async () => {
    const api = stubMember({})

    renderMember()
    await userEvent.click(await screen.findByRole('button', { name: /^Période/ }))
    await userEvent.click(screen.getByRole('menuitemradio', { name: '90 derniers jours' }))

    expect(askedUrls(api)).toContain('/api/admin/insight/members/120?days=90')
  })

  it('moves the member to the team', async () => {
    let isTeam = false
    const api = stubApi({
      'GET /api/admin/insight/members/120': () => memberDetailWith({ team: isTeam }),
      'PUT /api/admin/moderation/members/120/team': () => {
        isTeam = true

        return null
      },
      ...noAction,
    })

    renderMember()
    await userEvent.selectOptions(await screen.findByRole('combobox', { name: 'Groupe' }), 'Nous')

    expect(await screen.findByText('Moonquill compte avec nous')).toBeInTheDocument()
    expect(screen.getByRole('combobox', { name: 'Groupe' })).toHaveDisplayValue('Nous')
    expect(api.mock.calls.map(([, init]) => init?.body)).toContain('{"team":true}')
  })

  it('leaves the member where they are when the API refuses', async () => {
    stubMember({}, { 'PUT /api/admin/moderation/members/120/team': Response.json({ message: 'Impossible.' }, { status: 409 }) })
    renderMember()
    await userEvent.selectOptions(await screen.findByRole('combobox', { name: 'Groupe' }), 'Nous')

    expect(await screen.findByText('Impossible.')).toBeInTheDocument()
    expect(screen.getByRole('combobox', { name: 'Groupe' })).toHaveDisplayValue('Membre')
  })

  it('says that nobody is there for an address without a number, and asks nothing', () => {
    const api = stubApi({})

    renderMember('moonquill')

    expect(screen.getByText(/Ce membre n’existe pas/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Voir tous les membres' })).toHaveAttribute('href', '/admin/membres')
    expect(api).not.toHaveBeenCalled()
  })

  it('says that nobody is there for an account that was deleted', async () => {
    stubApi(noAction)
    renderMember()

    expect(await screen.findByText(/Ce membre n’existe pas/)).toBeInTheDocument()
  })
})
