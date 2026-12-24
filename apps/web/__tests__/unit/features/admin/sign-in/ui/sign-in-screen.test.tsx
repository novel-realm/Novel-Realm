import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route, Routes } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { SignInScreen } from '@/features/admin/sign-in'
import { renderWithClient } from '../../../../../support/render-with-client'
import { stubApi, type StubAnswers } from '../../../../../support/stub-api'

function signInWith(answers: StubAnswers) {
  const fetchMock = stubApi(answers)

  renderWithClient(
    <Routes>
      <Route path='/admin' element={<p>Tableau de bord</p>} />
      <Route path='*' element={<SignInScreen />} />
    </Routes>,
  )

  return fetchMock
}

async function submit() {
  await userEvent.type(screen.getByLabelText('E-mail'), 'admin@example.test')
  await userEvent.type(screen.getByLabelText('Mot de passe'), 'secret-of-a-test{Enter}')
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('SignInScreen', () => {
  it('opens the admin space to an administrator', async () => {
    signInWith({ 'POST /api/auth/login': {}, 'GET /api/users/me': { pseudo: 'lune', admin: true } })
    await submit()

    expect(await screen.findByText('Tableau de bord')).toBeInTheDocument()
  })

  it('signs out at once an account that is not one of an administrator', async () => {
    const fetchMock = signInWith({
      'POST /api/auth/login': {},
      'GET /api/users/me': { pseudo: 'lune', admin: false },
      'POST /api/auth/logout': null,
    })

    await submit()

    expect(await screen.findByRole('alert')).toHaveTextContent('Ce compte n’a pas accès à l’administration.')
    expect(fetchMock.mock.lastCall?.[0]).toMatch(/\/api\/auth\/logout$/)
  })

  it('says why the server refused', async () => {
    signInWith({ 'POST /api/auth/login': Response.json({ message: 'E-mail ou mot de passe incorrect.' }, { status: 401 }) })
    await submit()

    expect(await screen.findByRole('alert')).toHaveTextContent('E-mail ou mot de passe incorrect.')
  })
})
