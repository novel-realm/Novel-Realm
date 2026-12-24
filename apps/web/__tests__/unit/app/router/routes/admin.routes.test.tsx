import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import { createMemoryRouter } from 'react-router'
import { RouterProvider } from 'react-router/dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createRoutes } from '@/app/router/routes/app.routes'
import { testQueryClient } from '../../../../support/render-with-client'
import { settled } from '../../../../support/settled-router'
import { stubApi, type StubAnswers } from '../../../../support/stub-api'

const ADMINISTRATOR: StubAnswers = { 'GET /api/users/me': { id: 1, admin: true, pseudo: 'lune', email: 'lune@example.com' } }

const routers: ReturnType<typeof createMemoryRouter>[] = []

afterEach(() => {
  for (const router of routers.splice(0)) router.dispose()
  vi.unstubAllGlobals()
})

async function openAt(path: string, answers: StubAnswers) {
  stubApi(answers)
  const router = createMemoryRouter(createRoutes(), { initialEntries: [path] })

  routers.push(router)
  render(
    <QueryClientProvider client={testQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  await settled(router)

  return router
}

describe('the routes of the admin space', () => {
  it.each([
    ['/admin', 'Vue d’ensemble'],
    ['/admin/romans', 'Romans'],
    ['/admin/romans/5', 'Romans'],
    ['/admin/sources', 'Sources'],
    ['/admin/sources/chikari', 'Sources'],
    ['/admin/membres', 'Membres'],
    ['/admin/membres/5', 'Membres'],
    ['/admin/retention', 'Rétention'],
    ['/admin/discussions', 'Discussions'],
    ['/admin/moderation', 'Modération'],
    ['/admin/moderation/journal', 'Modération'],
    ['/admin/doublons', 'Doublons'],
    ['/admin/application', 'Application'],
  ])('opens %s on its page', async (path, title) => {
    const router = await openAt(path, ADMINISTRATOR)

    await waitFor(() => {
      expect(screen.getByRole('heading', { level: 1, name: new RegExp(`^${title}`) })).toBeInTheDocument()
    })
    expect(router.state.location.pathname).toBe(path)
  })

  it('asks a visitor to sign in before any page', async () => {
    const router = await openAt('/admin/membres', { 'GET /api/users/me': Response.json({ message: 'Non' }, { status: 401 }) })

    expect(await screen.findByLabelText('Mot de passe')).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/admin/connexion')
  })
})
