import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route, Routes } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { PageRegion } from '@/features/admin/frame'
import { ApiError } from '@/lib/api/api.error'
import { renderWithClient } from '../../../../../support/render-with-client'

const IDLE = { data: undefined, error: null, isPending: false }

function region(read: Partial<typeof IDLE> | { error: Error }, refetch = vi.fn()) {
  return (
    <Routes>
      <Route path='/admin/connexion' element={<p>Connexion</p>} />
      <Route path='*' element={<PageRegion<string> read={{ ...IDLE, ...read, refetch }}>{(text) => <p>{text}</p>}</PageRegion>} />
    </Routes>
  )
}

describe('PageRegion', () => {
  it('leads to the sign-in once the session has ended', () => {
    renderWithClient(region({ error: new ApiError(401, 'Connecte-toi.') }))

    expect(screen.getByText('Connexion')).toBeInTheDocument()
  })

  it('gives the reason of the API, or says the server is silent, and tries again', async () => {
    const refetch = vi.fn()
    const { unmount } = renderWithClient(region({ error: new ApiError(500, 'Réessaie plus tard.') }, refetch))

    expect(screen.getByRole('alert')).toHaveTextContent('Réessaie plus tard.')
    unmount()

    renderWithClient(region({ error: new TypeError('Failed to fetch') }, refetch))
    expect(screen.getByRole('alert')).toHaveTextContent('Le serveur ne répond pas.')

    await userEvent.click(screen.getByRole('button', { name: 'Réessayer' }))
    expect(refetch).toHaveBeenCalledOnce()
  })
})
