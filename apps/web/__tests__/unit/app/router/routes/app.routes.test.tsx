import { screen } from '@testing-library/react'
import { createMemoryRouter } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createRoutes } from '@/app/router/routes/app.routes'
import { openSite } from '../../../../support/open-site'
import { settled } from '../../../../support/settled-router'
import { stubApi } from '../../../../support/stub-api'

const routers: ReturnType<typeof createMemoryRouter>[] = []

afterEach(() => {
  for (const router of routers.splice(0)) router.dispose()
  vi.unstubAllGlobals()
})

async function routerAt(path: string) {
  const router = createMemoryRouter(createRoutes(), { initialEntries: [path] })

  routers.push(router)
  router.initialize()
  await settled(router)

  return router
}

describe('the route tree', () => {
  it('opens the public page at the root', async () => {
    const router = await routerAt('/')

    expect(router.state.location.pathname).toBe('/')
    expect(router.state.errors).toBeNull()
  })

  it('leads any other path to the public page', async () => {
    const router = await routerAt('/historique')

    expect(router.state.location.pathname).toBe('/')
  })

  it('shows the public page at the root', async () => {
    stubApi({ 'GET /api/releases/latest': { version: null, apkUrl: null, notesUrl: null, minimumVersion: null } })
    routers.push(await openSite('/'))

    expect(await screen.findByRole('heading', { name: 'Just one more chapter.' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Novel Realm' })).toBeInTheDocument()
  })
})
