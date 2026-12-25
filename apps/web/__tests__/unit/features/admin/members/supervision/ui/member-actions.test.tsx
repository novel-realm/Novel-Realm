import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { MemberScreen } from '@/features/admin/members'
import { paths } from '@/lib/routing/paths.constants'
import { actionWith, memberDetailWith, memberWith } from '../../../../../../support/admin-members'
import { renderAdminRoute } from '../../../../../../support/render-admin-route'
import { stubApi, type StubAnswers } from '../../../../../../support/stub-api'

const MEMBER = '/api/admin/moderation/members/120'
/** What the API makes up for the member. */
const MADE = 'lune-7F3k'

const suspension = { id: 4, reason: 'SPAM', startedAt: '2026-12-20T10:00:00Z', endsAt: '2026-12-27T10:00:00Z' } as const

function renderMember(answers: StubAnswers, detail: () => object = () => memberDetailWith()) {
  const api = stubApi({
    'GET /api/admin/insight/members/120': detail,
    'GET /api/admin/moderation/actions': { actions: [], total: 0 },
    ...answers,
  })

  return { api, ...renderAdminRoute({ path: paths.admin.member(':id'), at: '/admin/membres/120', page: <MemberScreen /> }) }
}

async function openDialog(action: string) {
  await userEvent.click(await screen.findByRole('button', { name: action }))

  return screen.getByRole('dialog')
}

/** What a write sent to the API. */
function sentTo(api: ReturnType<typeof stubApi>, method: string): unknown[] {
  return api.mock.calls.filter(([, init]) => init?.method === method).map(([, init]) => init?.body)
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('MemberActions', () => {
  it('renames a member, shows the new pseudo and offers to undo', async () => {
    let pseudo = 'Moonquill'
    const { api } = renderMember(
      {
        [`PUT ${MEMBER}/pseudo`]: () => {
          pseudo = 'Ombrelune'

          return actionWith({ kind: 'RENAMED', detail: 'Ombrelune' })
        },
        'POST /api/admin/moderation/actions/7/undo': () => {
          pseudo = 'Moonquill'

          return null
        },
      },
      () => memberDetailWith({ member: memberWith({ pseudo }) }),
    )
    const dialog = within(await openDialog('Renommer'))
    const field = dialog.getByRole('textbox', { name: 'Pseudo' })

    await userEvent.clear(field)
    await userEvent.type(field, '  Ombrelune ')
    await userEvent.click(dialog.getByRole('button', { name: 'Renommer' }))

    expect(await screen.findByRole('heading', { name: /Ombrelune$/ })).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(sentTo(api, 'PUT')).toEqual(['{"pseudo":"Ombrelune"}'])

    await userEvent.click(screen.getByRole('button', { name: 'Annuler' }))

    expect(await screen.findByRole('heading', { name: /Moonquill$/ })).toBeInTheDocument()
  })

  it('sends nothing for the pseudo the member already has', async () => {
    const { api } = renderMember({})
    const dialog = within(await openDialog('Renommer'))

    await userEvent.click(dialog.getByRole('button', { name: 'Renommer' }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(sentTo(api, 'PUT')).toEqual([])
  })

  it('keeps the dialog open with the reason of a refusal, said once', async () => {
    const refusal = { message: 'Ce compte est celui d’un administrateur.', code: 'ADMIN_PROTECTED' }

    renderMember({ [`PUT ${MEMBER}/suspension`]: Response.json(refusal, { status: 403 }) })
    const dialog = within(await openDialog('Suspendre'))

    await userEvent.click(dialog.getByRole('button', { name: 'Suspendre' }))

    expect(await dialog.findByRole('alert')).toHaveTextContent('Ce compte est celui d’un administrateur.')
    expect(screen.getAllByText('Ce compte est celui d’un administrateur.')).toHaveLength(1)
  })

  it('names what is wrong with a pseudo the API does not take', async () => {
    const refusal = { message: 'Validation échouée', errors: { pseudo: 'Le pseudo est obligatoire' } }

    renderMember({ [`PUT ${MEMBER}/pseudo`]: Response.json(refusal, { status: 400 }) })
    const dialog = within(await openDialog('Renommer'))

    await userEvent.type(dialog.getByRole('textbox', { name: 'Pseudo' }), 'x')
    await userEvent.click(dialog.getByRole('button', { name: 'Renommer' }))

    expect(await dialog.findByRole('alert')).toHaveTextContent('Le pseudo est obligatoire')
  })

  it('suspends for a time and a reason, then lifts the suspension', async () => {
    let isSuspended = false
    const { api } = renderMember(
      {
        [`PUT ${MEMBER}/suspension`]: () => {
          isSuspended = true

          return actionWith({ suspension: 'THIRTY_DAYS', reason: 'SPAM' })
        },
        [`DELETE ${MEMBER}/suspension`]: () => {
          isSuspended = false

          return actionWith({ kind: 'LIFTED_SUSPENSION' })
        },
      },
      () => memberDetailWith({ suspension: isSuspended ? suspension : null }),
    )
    const dialog = within(await openDialog('Suspendre'))

    await userEvent.selectOptions(dialog.getByRole('combobox', { name: 'Durée' }), '30 jours')
    await userEvent.selectOptions(dialog.getByRole('combobox', { name: 'Raison' }), 'Spam')
    await userEvent.click(dialog.getByRole('button', { name: 'Suspendre' }))

    expect(await screen.findByText('Suspendu jusqu’au 27 déc.')).toBeInTheDocument()
    expect(sentTo(api, 'PUT')).toEqual([
      JSON.stringify({
        length: 'THIRTY_DAYS',
        reason: 'SPAM',
        message: 'Your account is suspended. Reason: spam. You cannot post for 30 days.',
      }),
    ])

    await userEvent.click(screen.getByRole('button', { name: 'Lever la suspension' }))

    expect(await screen.findByRole('button', { name: 'Suspendre' })).toBeInTheDocument()
    expect(screen.getByText(/suspension levée/)).toBeInTheDocument()
  })

  it('sends the words of the administrator, and none when they are removed', async () => {
    const { api } = renderMember({ [`PUT ${MEMBER}/suspension`]: actionWith({ suspension: 'SEVEN_DAYS' }) })
    const dialog = within(await openDialog('Suspendre'))
    const field = dialog.getByRole('textbox', { name: 'Message envoyé à Moonquill' })

    await userEvent.clear(field)
    await userEvent.type(field, 'Trop de spoilers.')
    await userEvent.selectOptions(dialog.getByRole('combobox', { name: 'Raison' }), 'Spam')

    expect(field).toHaveValue('Your account is suspended. Reason: spam. You cannot post for 7 days.')

    await userEvent.clear(field)

    expect(dialog.getByText('Sans texte, aucun mail ne part.')).toBeInTheDocument()

    await userEvent.type(field, ' Trop de spam. ')
    await userEvent.click(dialog.getByRole('button', { name: 'Suspendre' }))

    await waitFor(() => {
      expect(sentTo(api, 'PUT')).toEqual(['{"length":"SEVEN_DAYS","reason":"SPAM","message":"Trop de spam."}'])
    })
  })

  it('shows a temporary password once, copies it and keeps it nowhere', async () => {
    const user = userEvent.setup()
    const { client } = renderMember({ [`POST ${MEMBER}/temporary-password`]: { password: MADE } })
    const question = within(await openDialog('Mot de passe'))

    await user.click(question.getByRole('button', { name: 'Créer' }))

    const answer = within(await screen.findByRole('dialog', { description: /ne s’affichera plus/ }))

    expect(answer.getByText(MADE)).toBeInTheDocument()

    await user.click(answer.getByRole('button', { name: 'Copier' }))

    expect(await answer.findByRole('button', { name: 'Copié' })).toBeInTheDocument()
    expect(await navigator.clipboard.readText()).toBe(MADE)

    const kept = [
      ...client
        .getQueryCache()
        .getAll()
        .map(({ state }) => state),
      ...client
        .getMutationCache()
        .getAll()
        .map(({ state }) => state),
    ]

    expect(JSON.stringify(kept)).not.toContain(MADE)

    await user.click(answer.getByRole('button', { name: 'Fermer' }))

    expect(screen.queryByText(MADE)).not.toBeInTheDocument()
  })

  it('offers no password for an account that signs in with Google', async () => {
    renderMember({}, () => memberDetailWith({ passwordAccount: false }))

    expect(await screen.findByRole('button', { name: 'Renommer' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Mot de passe' })).not.toBeInTheDocument()
  })

  it('says that a final suspension has no end', async () => {
    renderMember({}, () => memberDetailWith({ suspension: { ...suspension, endsAt: null } }))

    expect(await screen.findByText('Suspendu définitivement')).toBeInTheDocument()
  })
})
