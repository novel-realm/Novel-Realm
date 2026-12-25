import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import type { ReactElement, ReactNode } from 'react'
import { MemoryRouter } from 'react-router'

/** A cache of its own for one test, with the site's defaults: no retry. */
export function testQueryClient(): QueryClient {
  return new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } })
}

function clientWrapper(client: QueryClient) {
  return function ClientWrapper({ children }: Readonly<{ children: ReactNode }>) {
    return (
      <QueryClientProvider client={client}>
        <MemoryRouter>{children}</MemoryRouter>
      </QueryClientProvider>
    )
  }
}

/** Renders inside a fresh query cache and a router, as a page of the site renders. */
export function renderWithClient(ui: ReactElement, client: QueryClient = testQueryClient()) {
  return { client, ...render(ui, { wrapper: clientWrapper(client) }) }
}
