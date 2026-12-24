import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { DiscussionsScreen } from '@/features/admin/discussions'
import type { ApiResponse } from '@/lib/api/api.call'
import { paths } from '@/lib/routing/paths.constants'
import { actionWith, period } from '../../../../../../support/admin-members'
import { askedUrls } from '../../../../../../support/asked-urls'
import { renderAdminRoute } from '../../../../../../support/render-admin-route'
import { stubApi, type StubAnswers } from '../../../../../../support/stub-api'

type Discussions = ApiResponse<'/api/admin/insight/discussions', 'get'>
type Message = ApiResponse<'/api/admin/insight/messages', 'get'>['messages'][number]

const metric = { previousTotal: 201, daily: [7, 11, 9], previousDaily: [3, 4, 5], trackedSince: '2026-11-01' }
const now = new Date().toISOString()

const discussions: Discussions = {
  period,
  metrics: [
    { ...metric, kind: 'MESSAGES', total: 299 },
    { ...metric, kind: 'WRITERS', total: 70 },
  ],
  novels: [{ novelId: 3, title: 'Shadow Slave', comments: 32, members: 12, passageComments: 20, chapterComments: 10, reviews: 2 }],
  members: [
    { memberId: 1, pseudo: 'Silentlynx', messages: 30, passageComments: 20, chapterComments: 4, reviews: 1, feedMessages: 5, lastAt: now },
    { memberId: 2, pseudo: 'Noctis', messages: 10, passageComments: 10, chapterComments: 0, reviews: 0, feedMessages: 0, lastAt: now },
  ],
}

const message: Message = {
  kind: 'PASSAGE_COMMENT',
  id: 900,
  memberId: 2,
  pseudo: 'Noctis',
  body: 'Attends le chapitre 900.',
  spoiler: false,
  hidden: false,
  novelId: 3,
  novelTitle: 'Shadow Slave',
  chapter: 214,
  rating: null,
  writtenAt: now,
}

function openDiscussions(answers: StubAnswers = {}) {
  const api = stubApi({
    'GET /api/admin/insight/discussions': discussions,
    'GET /api/admin/insight/messages': { messages: [message], total: 31 },
    'GET /api/admin/insight/chapters': { period, chapters: [] },
    ...answers,
  })

  renderAdminRoute({ path: paths.admin.discussions, page: <DiscussionsScreen /> })

  return api
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('DiscussionsScreen', () => {
  it('shows the figures over the messages, a page asked at a time', async () => {
    const api = openDiscussions()

    expect(await screen.findByRole('button', { name: /^Messages\s*299/ })).toHaveAttribute('aria-pressed', 'true')
    expect(await screen.findByText('Attends le chapitre 900.')).toBeInTheDocument()
    expect(screen.getByText('1 à 20 sur 31')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Page suivante' }))

    expect(screen.getByText('21 à 31 sur 31')).toBeInTheDocument()
    expect(askedUrls(api)).toContain('/api/admin/insight/messages?days=28&group=ALL&page=1&size=20')
  })

  it('starts from the first page again for another period', async () => {
    const api = openDiscussions()

    await userEvent.click(await screen.findByRole('button', { name: 'Page suivante' }))
    await userEvent.click(screen.getByRole('button', { name: /^Période/ }))
    await userEvent.click(screen.getByRole('menuitemradio', { name: '7 derniers jours' }))

    expect(await screen.findByText('1 à 20 sur 31')).toBeInTheDocument()
    expect(askedUrls(api)).toContain('/api/admin/insight/messages?days=7&group=ALL&page=0&size=20')
    expect(askedUrls(api)).not.toContain('/api/admin/insight/messages?days=7&group=ALL&page=1&size=20')
  })

  it('hides a message at once and takes it back', async () => {
    let hidden = false
    const api = openDiscussions({
      'GET /api/admin/insight/messages': () => ({ messages: [{ ...message, hidden }], total: 1 }),
      'POST /api/admin/moderation/messages/PASSAGE_COMMENT/900/hide': () => {
        hidden = true

        return actionWith({ kind: 'HID_MESSAGE', pseudo: 'Noctis' })
      },
      'POST /api/admin/moderation/actions/7/undo': () => {
        hidden = false

        return null
      },
    })

    await userEvent.click(await screen.findByRole('button', { name: 'Masquer le message de Noctis' }))

    expect(await screen.findByRole('cell', { name: 'Masqué' })).toBeInTheDocument()
    expect(screen.getByText(/^Noctis\s: message masqué$/)).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Annuler' }))

    expect(await screen.findByText('Attends le chapitre 900.')).toBeInTheDocument()
    expect(askedUrls(api)).toContain('/api/admin/moderation/actions/7/undo')
  })

  it('says why a message could not be hidden', async () => {
    openDiscussions({
      'POST /api/admin/moderation/messages/PASSAGE_COMMENT/900/hide': Response.json({ message: 'Déjà masqué.' }, { status: 409 }),
    })
    await userEvent.click(await screen.findByRole('button', { name: 'Masquer le message de Noctis' }))

    expect(await screen.findByText('Déjà masqué.')).toBeInTheDocument()
  })

  it('ranks the novels and the members by what was written', async () => {
    openDiscussions()
    await userEvent.click(await screen.findByRole('button', { name: 'Par roman1' }))

    expect(screen.getByRole('link', { name: 'Shadow Slave' })).toHaveAttribute('href', '/admin/romans/3')

    await userEvent.click(screen.getByRole('button', { name: 'Par membre2' }))

    const first = within(screen.getByRole('row', { name: /Silentlynx/ }))

    expect(first.getByRole('link', { name: 'Silentlynx' })).toHaveAttribute('href', '/admin/membres/1')
    expect(first.getByText(/^75\s%$/)).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Fil' }))
    await userEvent.click(screen.getByRole('button', { name: 'Fil' }))

    expect(screen.getAllByRole('link').map((link) => link.textContent)).toEqual(['Noctis', 'Silentlynx'])
  })

  it.each(['Commentaires', 'Membres', 'Passages', 'Chapitres', 'Avis'])(
    'sorts the novels by their %s, the greatest first',
    async (label) => {
      const quieter = {
        novelId: 4,
        title: 'Mother of Learning',
        comments: 3,
        members: 1,
        passageComments: 2,
        chapterComments: 1,
        reviews: 0,
      }

      openDiscussions({ 'GET /api/admin/insight/discussions': { ...discussions, novels: [quieter, ...discussions.novels] } })
      await userEvent.click(await screen.findByRole('button', { name: 'Par roman2' }))
      await userEvent.click(screen.getByRole('button', { name: label }))

      expect(screen.getAllByRole('link').map((link) => link.textContent)).toEqual(['Shadow Slave', 'Mother of Learning'])
    },
  )

  it('says that nobody wrote in an empty period', async () => {
    openDiscussions({
      'GET /api/admin/insight/discussions': { ...discussions, novels: [], members: [] },
      'GET /api/admin/insight/messages': { messages: [], total: 0 },
    })

    expect(await screen.findByText('Aucun message.')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Par chapitre0' }))
    expect(screen.getByText('Personne n’a commenté sur la période.')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Par membre0' }))
    expect(screen.getByText('Personne n’a écrit sur la période.')).toBeInTheDocument()
  })

  it('says why the page is not there', async () => {
    openDiscussions({ 'GET /api/admin/insight/discussions': Response.json({ message: 'Panne.' }, { status: 500 }) })

    expect(await screen.findByRole('alert')).toHaveTextContent('Panne.')
  })
})
