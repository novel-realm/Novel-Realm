import { QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import type { ReactElement } from 'react'
import { MemoryRouter, Route, Routes, type InitialEntry } from 'react-router'
import { ToastProvider } from '@/components/toast/state/toast.provider'
import { ScopeProvider } from '@/features/admin/scope'
import { testQueryClient } from './render-with-client'

interface AdminRoute {
  /** The path of the page, such as `/admin/membres/:id`. */
  path: string
  /** Where the reader is; the path itself by default. */
  at?: InitialEntry
  page: ReactElement
}

/** Renders a page of the admin space at its address, with what the space and its shell give it, its messages included. */
export function renderAdminRoute({ path, at = path, page }: AdminRoute) {
  const client = testQueryClient()

  return {
    client,
    ...render(
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={[at]}>
          <ToastProvider>
            <ScopeProvider>
              <Routes>
                <Route path={path} element={page} />
              </Routes>
            </ScopeProvider>
          </ToastProvider>
        </MemoryRouter>
      </QueryClientProvider>,
    ),
  }
}
