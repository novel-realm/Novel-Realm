import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '@/components/toast/state/toast.provider'
import { ModerationScreen } from '@/features/admin/moderation'
import { CASES, CONVERSATION_CASE, POST_CASE, REPLY_CASE, WRITTEN_MESSAGE } from '../../../../../../support/moderation-cases'
import { renderAdminPage } from '../../../../../../support/render-admin-page'
import { stubApi, type StubAnswers } from '../../../../../../support/stub-api'

const ANSWERS: StubAnswers = {
  'GET /api/admin/moderation/cases': { items: CASES, nextCursor: null },
  'GET /api/admin/moderation/cases/11': REPLY_CASE,
  'GET /api/admin/moderation/cases/12': POST_CASE,
  'GET /api/admin/moderation/cases/13': CONVERSATION_CASE,
  'GET /api/admin/moderation/actions': { actions: [], total: 4 },
  'GET /api/admin/insight/messages': {
    messages: [
      WRITTEN_MESSAGE,
      { ...WRITTEN_MESSAGE, id: 2, kind: 'REPLY', body: REPLY_CASE.summary.excerpt },
      { ...WRITTEN_MESSAGE, id: 3, kind: 'POST', body: null, novelTitle: null, hidden: true },
    ],
    total: 3,
  },
}

function showQueue(answers: StubAnswers = {}) {
  stubApi({ ...ANSWERS, ...answers })
  renderAdminPage(
    <ToastProvider>
      <ModerationScreen />
    </ToastProvider>,
  )
}

const caseShown = () => screen.findByRole('region', { name: 'Cas' })
const openCase = async (pseudo: string) => {
  await userEvent.click(await screen.findByRole('button', { name: new RegExp(pseudo) }))
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('ModerationScreen', () => {
  it('lists what waits, the oldest first, and opens it', async () => {
    showQueue()

    const list = await screen.findByRole('navigation', { name: 'Cas à traiter' })
    const [first, second, third] = within(list).getAllByRole('button')

    expect(first).toHaveTextContent('Harcèlement2 jArrête d’écrire ici.Zeph1 signalement')
    expect(first).toHaveAttribute('aria-current', 'true')
    expect(second).toHaveTextContent('2 signalements')
    expect(third).toHaveTextContent('Conversation privée')
    expect(await screen.findByRole('heading', { name: 'Post de Mirobole' })).toBeInTheDocument()
    expect(await screen.findByRole('link', { name: /Journal\s*4/ })).toBeInTheDocument()
  })

  it('shows the message among the others, who reported it and what its author wrote elsewhere', async () => {
    showQueue()

    const reports = await screen.findByRole('table', { name: 'Signalements' })
    const others = await screen.findByRole('table', { name: 'Autres messages de Zeph' })

    expect(within(await caseShown()).getByText('Cet arc traîne un peu, non ?')).toBeInTheDocument()
    expect(reports).toHaveTextContent('Troisième fois cette semaine.')
    expect(within(reports).queryByRole('columnheader', { name: 'Lu jusqu’au' })).not.toBeInTheDocument()
    expect(others).toHaveTextContent('Shadow Slave, ch. 388')
    expect(others).toHaveTextContent('Masqué : Sans texte')
    expect(others).not.toHaveTextContent('Arrête d’écrire ici.')
  })

  it('shows how far the reporters had read, and the pictures of the oldest report', async () => {
    showQueue()
    await openCase('Arcadia')

    const reports = await screen.findByRole('table', { name: 'Signalements' })

    expect(reports).toHaveTextContent('ch. 80')
    expect(reports).toHaveTextContent('Pas ouvert')
    expect(screen.getByRole('link', { name: 'Shadow Slave' })).toHaveAttribute('href', '/admin/romans/9')
    expect(screen.getAllByRole('img', { name: /^Pièce jointe/ }).map((picture) => picture.getAttribute('src'))).toEqual([
      'http://localhost:8080/api/admin/reports/submissions/102/images/0',
      'http://localhost:8080/api/admin/reports/submissions/102/images/1',
    ])
  })

  it('says what of a private conversation stays private, and who wrote it', async () => {
    showQueue()
    await openCase('Brume')

    expect(await screen.findByText('C’est toute la conversation qui est signalée. Ses messages restent privés.')).toBeInTheDocument()
    expect(screen.getByText('Jusqu’au 19 janvier 2027')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Brume' })).toHaveAttribute('href', '/admin/membres/3')
    expect(screen.queryByRole('combobox', { name: 'Décision' })).not.toBeInTheDocument()
  })

  it('comes back to the list from a case', async () => {
    showQueue()
    await openCase('Arcadia')
    await userEvent.click(within(await caseShown()).getByRole('button', { name: 'Retour à la liste' }))

    expect(await screen.findByRole('heading', { name: 'Post de Mirobole' })).toBeInTheDocument()
  })

  it('says that all is settled when nothing waits', async () => {
    showQueue({ 'GET /api/admin/moderation/cases': { items: [], nextCursor: null } })

    expect(await screen.findByText('Tout est traité. Les prochains signalements arriveront ici.')).toBeInTheDocument()
  })

  it('offers to try again when the list cannot be read', async () => {
    showQueue({ 'GET /api/admin/moderation/cases': Response.json({ message: 'Le serveur est occupé.' }, { status: 503 }) })

    expect(await screen.findByRole('alert')).toHaveTextContent('Le serveur est occupé.')
    expect(screen.getByRole('button', { name: 'Réessayer' })).toBeInTheDocument()
  })
})
