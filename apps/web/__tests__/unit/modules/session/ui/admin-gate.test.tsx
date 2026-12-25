import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route, Routes, useLocation } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AdminGate } from '@/modules/session'
import { renderWithClient } from '../../../../support/render-with-client'
import { stubApi } from '../../../../support/stub-api'

function SignIn() {
  return <p>{`Connexion, puis ${(useLocation().state as { from: string }).from}`}</p>
}

const gate = (
  <Routes>
    <Route path='/admin/connexion' element={<SignIn />} />
    <Route path='*' element={<AdminGate>Tableau de bord</AdminGate>} />
  </Routes>
)

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('AdminGate', () => {
  it('lets an administrator in', async () => {
    stubApi({ 'GET /api/users/me': { pseudo: 'lune', admin: true } })
    renderWithClient(gate)

    expect(await screen.findByText('Tableau de bord')).toBeInTheDocument()
  })

  it.each([
    ['nobody is signed in', Response.json({ message: 'Connecte-toi.' }, { status: 401 })],
    ['the member is not an administrator', { pseudo: 'lune', admin: false }],
  ])('leads to the sign-in and remembers the page when %s', async (_, answer) => {
    stubApi({ 'GET /api/users/me': answer })
    renderWithClient(gate)

    expect(await screen.findByText('Connexion, puis /')).toBeInTheDocument()
  })

  it('does not take a server that is down for a sign-out', async () => {
    stubApi({ 'GET /api/users/me': Response.json({ message: 'Panne' }, { status: 500 }) })
    renderWithClient(gate)
    expect(await screen.findByRole('alert')).toHaveTextContent('Le serveur ne répond pas.')

    stubApi({ 'GET /api/users/me': { pseudo: 'lune', admin: true } })
    await userEvent.click(screen.getByRole('button', { name: 'Réessayer' }))
    expect(await screen.findByText('Tableau de bord')).toBeInTheDocument()
  })
})
