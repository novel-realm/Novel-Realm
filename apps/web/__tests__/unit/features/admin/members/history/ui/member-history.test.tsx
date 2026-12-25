import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { MemberHistory } from '@/features/admin/members/history/ui/member-history'
import type { ApiResponse } from '@/lib/api/api.call'
import { actionWith, memberDetailWith, memberWith } from '../../../../../../support/admin-members'
import { askedUrls } from '../../../../../../support/asked-urls'
import { renderWithClient } from '../../../../../../support/render-with-client'
import { stubApi } from '../../../../../../support/stub-api'

type MemberNovel = ApiResponse<'/api/admin/insight/members/{id}', 'get'>['novels'][number]

const novel: MemberNovel = {
  novelId: 3,
  title: 'Reverend Insanity',
  source: 'novelbin',
  kept: true,
  chapter: 88,
  chapters: 352,
  readingDays: 2,
  readingTimeMs: 7_200_000,
  lastReadAt: new Date().toISOString(),
}

const imported: MemberNovel = {
  ...novel,
  novelId: null,
  title: 'Un import',
  kept: false,
  chapter: 0,
  chapters: 0,
  readingDays: 0,
  readingTimeMs: 0,
  lastReadAt: null,
}

const message = {
  kind: 'CHAPTER_COMMENT',
  id: 9,
  memberId: 120,
  pseudo: 'Moonquill',
  body: 'Il fallait oser.',
  spoiler: false,
  hidden: false,
  novelId: null,
  novelTitle: null,
  chapter: 12,
  rating: null,
  writtenAt: '2026-12-01T10:00:00Z',
}

const rowOf = (name: RegExp) => screen.getByRole('row', { name })

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('MemberHistory', () => {
  it('tells how far the member is in each novel, and links those that have a page', () => {
    stubApi({})
    renderWithClient(<MemberHistory detail={memberDetailWith({ novels: [novel, imported] })} />)

    const read = within(rowOf(/Reverend Insanity/))

    expect(read.getByRole('link', { name: 'Reverend Insanity' })).toHaveAttribute('href', '/admin/romans/3')
    expect(read.getByText('sur 352')).toBeInTheDocument()
    expect(read.getByText(/^25\s%$/)).toBeInTheDocument()
    expect(read.getByText(/^1\sh\s00$/)).toBeInTheDocument()

    const kept = within(rowOf(/Un import/))

    expect(kept.queryByRole('link')).not.toBeInTheDocument()
    expect(kept.getByText('Importé')).toBeInTheDocument()
  })

  it.each(['Chapitre', 'Avancée', 'Jours lus', 'Temps lu', 'Dernière lecture'])('sorts by %s, what is unknown last', async (label) => {
    stubApi({})
    renderWithClient(<MemberHistory detail={memberDetailWith({ novels: [imported, novel] })} />)

    await userEvent.click(screen.getByRole('button', { name: label }))

    expect(screen.getAllByRole('row').map((row) => row.textContent)[1]).toContain('Reverend Insanity')
  })

  it('hides the titles of a private profile and leads nowhere', () => {
    const hidden = { ...novel, novelId: null, title: null }

    stubApi({})
    renderWithClient(
      <MemberHistory detail={memberDetailWith({ member: memberWith({ privateProfile: true }), novels: [hidden, { ...hidden }] })} />,
    )

    expect(screen.getAllByText('Titre caché')).toHaveLength(2)
    expect(screen.queryByRole('link')).not.toBeInTheDocument()
    expect(screen.getByText(/^Profil privé\s: titres cachés$/)).toBeInTheDocument()
  })

  it('reads the messages of the member a page at a time', async () => {
    const api = stubApi({ 'GET /api/admin/insight/messages': { messages: [message], total: 23 } })

    renderWithClient(<MemberHistory detail={memberDetailWith({ writtenMessages: 23 })} />)
    await userEvent.click(screen.getByRole('button', { name: 'Messages publics23' }))

    expect(await screen.findByText('Il fallait oser.')).toBeInTheDocument()
    expect(screen.getByRole('cell', { name: 'Titre caché' })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Page suivante' }))

    expect(askedUrls(api)).toContain('/api/admin/insight/messages?memberId=120&page=1&size=20')
  })

  it('lists what the team did, with the reason or that it was taken back', async () => {
    const actions = [
      actionWith({ id: 1, suspension: 'SEVEN_DAYS', reason: 'HARASSMENT' }),
      actionWith({ id: 2, kind: 'HID_MESSAGE', undoneAt: '2026-12-21T10:00:00Z' }),
      actionWith({ id: 3, kind: 'RESET_PASSWORD', mail: { text: 'Hello.', sentAt: '2026-12-20T10:03:00Z', waiting: false } }),
    ]

    stubApi({ 'GET /api/admin/moderation/actions': { actions, total: 3 } })
    renderWithClient(<MemberHistory detail={memberDetailWith()} />)
    await userEvent.click(await screen.findByRole('button', { name: 'Modération3' }))

    expect(within(rowOf(/Suspendu 7 jours/)).getByText('Harcèlement')).toBeInTheDocument()
    expect(within(rowOf(/Message masqué/)).getByText('Annulé')).toBeInTheDocument()
    expect(within(rowOf(/Mot de passe remplacé/)).getByText('—')).toBeInTheDocument()
    expect(within(rowOf(/Mot de passe remplacé/)).getByRole('button', { name: /^Envoyé/ })).toBeInTheDocument()
  })

  it('says that nothing happened to an account without a log', async () => {
    stubApi({ 'GET /api/admin/moderation/actions': { actions: [], total: 0 } })
    renderWithClient(<MemberHistory detail={memberDetailWith()} />)
    await userEvent.click(await screen.findByRole('button', { name: 'Modération0' }))

    expect(await screen.findByText('Aucun souci avec ce compte.')).toBeInTheDocument()
  })
})
