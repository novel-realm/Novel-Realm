import { screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { MessageTable } from '@/features/admin/discussions'
import type { ApiResponse } from '@/lib/api/api.call'
import { renderAdminRoute } from '../../../../../../support/render-admin-route'

type Message = ApiResponse<'/api/admin/insight/messages', 'get'>['messages'][number]

const message: Message = {
  kind: 'REVIEW',
  id: 1,
  memberId: 12,
  pseudo: 'Noctis',
  body: 'Une fin magnifique.',
  spoiler: true,
  hidden: false,
  novelId: 3,
  novelTitle: 'Shadow Slave',
  chapter: null,
  rating: 4,
  writtenAt: new Date().toISOString(),
}

const renderTable = (messages: Message[], isBrief = false) =>
  renderAdminRoute({ path: '/admin', page: <MessageTable messages={messages} isBrief={isBrief} /> })

describe('MessageTable', () => {
  it('says who wrote what, where and how', () => {
    renderTable([message])

    const row = within(screen.getByRole('row', { name: /Noctis/ }))

    expect(row.getByRole('link', { name: 'Noctis' })).toHaveAttribute('href', '/admin/membres/12')
    expect(row.getByText('Une fin magnifique.')).toBeInTheDocument()
    expect(row.getByRole('cell', { name: 'Avis 4 sur 5, spoiler' })).toBeInTheDocument()
    expect(row.getByRole('cell', { name: 'Shadow Slave' })).toBeInTheDocument()
  })

  it('shows a hidden message as such, without its words nor a way to hide it again', () => {
    renderTable([{ ...message, hidden: true }])

    expect(screen.getByRole('cell', { name: 'Masqué' })).toBeInTheDocument()
    expect(screen.queryByText('Une fin magnifique.')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Masquer/ })).not.toBeInTheDocument()
  })

  it('says that a shared quote has no words of its own', () => {
    renderTable([{ ...message, kind: 'POST', body: null, novelTitle: null, rating: null, spoiler: false }])

    expect(screen.getByRole('cell', { name: 'Sans texte' })).toBeInTheDocument()
  })

  it('keeps to when, who and what beside another list', () => {
    renderTable([message], true)

    expect(screen.getAllByRole('columnheader').map((header) => header.textContent)).toEqual(['Quand', 'Membre', 'Message'])
    expect(screen.queryByRole('button', { name: /Masquer/ })).not.toBeInTheDocument()
  })
})
