import type { ReactElement } from 'react'
import { ScopeProvider } from '@/features/admin/scope'
import { renderWithClient } from './render-with-client'

/** Renders a page of the admin space with what the shell gives it: the period, the group and the frame. */
export function renderAdminPage(page: ReactElement) {
  return renderWithClient(<ScopeProvider>{page}</ScopeProvider>)
}
