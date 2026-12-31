import { QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import { createMemoryRouter } from 'react-router'
import { RouterProvider } from 'react-router/dom'
import { createRoutes } from '@/app/router/routes/app.routes'
import { testQueryClient } from './render-with-client'
import { settled } from './settled-router'

/** Opens the whole site at an address, once its first page is loaded. */
export async function openSite(path: string) {
  const router = createMemoryRouter(createRoutes(), { initialEntries: [path] })

  router.initialize()
  await settled(router)
  render(
    <QueryClientProvider client={testQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )

  return router
}
