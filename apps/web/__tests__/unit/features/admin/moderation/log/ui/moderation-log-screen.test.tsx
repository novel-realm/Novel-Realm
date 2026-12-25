import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '@/components/toast/state/toast.provider'
import { ModerationLogScreen } from '@/features/admin/moderation'
import type { ModerationActionResponse } from '@/lib/api/schema'
import { CASES, HIDDEN_MESSAGE } from '../../../../../../support/moderation-cases'
import { renderAdminPage } from '../../../../../../support/render-admin-page'
import { stubApi } from '../../../../../../support/stub-api'

const LOG = 'GET /api/admin/moderation/actions'
const WAITING = { 'GET /api/admin/moderation/cases': { items: CASES, nextCursor: null } }

const UNDONE: ModerationActionResponse = { ...HIDDEN_MESSAGE, id: 199, pseudo: 'Ferro', undoneAt: '2026-12-21T10:00:00Z', undoable: false }
const PASSWORD: ModerationActionResponse = {
  ...HIDDEN_MESSAGE,
  id: 198,
  mail: null,
  kind: 'RESET_PASSWORD',
  pseudo: 'Basalt',
  reason: null,
  admin: null,
  undoable: false,
}

function showLog() {
  renderAdminPage(
    <ToastProvider>
      <ModerationLogScreen />
    </ToastProvider>,
  )
}

/** The cells of the row of a member, as they read. */
async function rowOf(pseudo: string) {
  const row = await screen.findByRole('row', { name: new RegExp(pseudo) })

  return { row, cells: within(row).getAllByRole('cell') }
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('ModerationLogScreen', () => {
  it('lists what was done, to whom, why and by whom, under the counts of both tabs', async () => {
    stubApi({ ...WAITING, [LOG]: { actions: [HIDDEN_MESSAGE, UNDONE, PASSWORD], total: 3 } })
    showLog()

    const { cells } = await rowOf('Zeph')

    expect(cells[1]).toHaveTextContent('Zeph')
    expect(cells[2]).toHaveTextContent('Message masqué')
    expect(cells[3]).toHaveTextContent('Harcèlement')
    expect(cells[4]).toHaveTextContent('Envoyé')
    expect(cells[5]).toHaveTextContent('Kaelis')
    expect(screen.getByRole('link', { name: 'Zeph' })).toHaveAttribute('href', '/admin/membres/1')
    expect(await screen.findByRole('link', { name: /À traiter\s*3/ })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Journal\s*3/ })).toBeInTheDocument()
  })

  it('names a closed account in French, without a link to its page', async () => {
    stubApi({ ...WAITING, [LOG]: { actions: [{ ...PASSWORD, pseudo: 'Deleted account' }], total: 1 } })
    showLog()

    expect(await screen.findByText('Compte supprimé')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Deleted account' })).not.toBeInTheDocument()
  })

  it('offers to undo what can be, and marks what was', async () => {
    stubApi({ ...WAITING, [LOG]: { actions: [HIDDEN_MESSAGE, UNDONE, PASSWORD], total: 3 } })
    showLog()

    const [zeph, ferro, basalt] = [await rowOf('Zeph'), await rowOf('Ferro'), await rowOf('Basalt')]

    expect(within(zeph.row).getByRole('button', { name: /^Annuler/ })).toBeInTheDocument()
    expect(ferro.cells[6]).toHaveTextContent('Annulé')
    expect(within(ferro.row).queryByRole('button', { name: /^Annuler/ })).not.toBeInTheDocument()
    expect(basalt.cells[6]).toBeEmptyDOMElement()
  })

  it('shows the mail a member was sent, and when', async () => {
    stubApi({ ...WAITING, [LOG]: { actions: [HIDDEN_MESSAGE, PASSWORD], total: 2 } })
    showLog()
    await userEvent.click(await screen.findByRole('button', { name: 'Envoyé\u00a0: lire le mail à Zeph' }))

    const mail = within(screen.getByRole('dialog', { name: 'Mail à Zeph' }))

    expect(mail.getByText('Your message has been hidden.')).toBeInTheDocument()
    expect(mail.getByText(/^Envoyé le 20 déc\./)).toBeInTheDocument()

    await userEvent.click(mail.getByRole('button', { name: 'Fermer' }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /lire le mail à Basalt/ })).not.toBeInTheDocument()
  })

  it('takes an action back, then reads the log again', async () => {
    let actions = [HIDDEN_MESSAGE]

    stubApi({
      ...WAITING,
      [LOG]: () => ({ actions, total: 1 }),
      'POST /api/admin/moderation/actions/200/undo': () => {
        actions = [{ ...HIDDEN_MESSAGE, undoneAt: '2026-12-21T10:00:00Z', undoable: false }]

        return null
      },
    })
    showLog()
    await userEvent.click(await screen.findByRole('button', { name: 'Annuler pour Zeph\u00a0: Message masqué' }))

    expect(await screen.findByText('Annulé')).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Action annulée')
  })

  it('asks the API for the next page', async () => {
    stubApi({
      ...WAITING,
      [LOG]: (url) => ({ actions: [url.searchParams.get('page') === '1' ? UNDONE : HIDDEN_MESSAGE], total: 21 }),
    })
    showLog()
    await screen.findByText('1 à 20 sur 21')
    await userEvent.click(screen.getByRole('button', { name: 'Page suivante' }))

    expect(await screen.findByRole('link', { name: 'Ferro' })).toBeInTheDocument()
    expect(screen.getByText('21 à 21 sur 21')).toBeInTheDocument()
  })

  it('says that nothing was done yet', async () => {
    stubApi({ ...WAITING, [LOG]: { actions: [], total: 0 } })
    showLog()

    expect(await screen.findByText('L’équipe n’a encore rien fait. Chaque décision s’inscrira ici.')).toBeInTheDocument()
  })

  it('offers to try again when the log cannot be read', async () => {
    let answer: object = Response.json({ message: 'Le serveur est occupé.' }, { status: 503 })

    stubApi({ ...WAITING, [LOG]: () => answer })
    showLog()
    await screen.findByText('Le serveur est occupé.')
    answer = { actions: [HIDDEN_MESSAGE], total: 1 }
    await userEvent.click(screen.getByRole('button', { name: 'Réessayer' }))

    await waitFor(() => {
      expect(screen.getByRole('link', { name: 'Zeph' })).toBeInTheDocument()
    })
  })
})
