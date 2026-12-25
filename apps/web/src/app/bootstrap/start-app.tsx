import { QueryClientProvider, type QueryClient } from '@tanstack/react-query'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { RouterProvider } from 'react-router/dom'
import { createAppRouter } from '../router/routes/app-router'
import { createQueryClient } from './query-client.config'

/**
 * The devtools of React Query, in a root of their own beside the site's. Only a development server calls it: the
 * production build reads `import.meta.env.DEV` as false and drops the call, this function and the chunk it would load.
 */
async function mountQueryDevtools(client: QueryClient): Promise<void> {
  const { ReactQueryDevtools } = await import('@tanstack/react-query-devtools')
  const container = document.createElement('div')

  document.body.append(container)
  createRoot(container).render(<ReactQueryDevtools buttonPosition='bottom-left' client={client} />)
}

export function startApp(container: HTMLElement): void {
  const client = createQueryClient()
  const router = createAppRouter()

  createRoot(container).render(
    <StrictMode>
      <QueryClientProvider client={client}>
        <RouterProvider router={router} />
      </QueryClientProvider>
    </StrictMode>,
  )

  if (import.meta.env.DEV) void mountQueryDevtools(client)
}
