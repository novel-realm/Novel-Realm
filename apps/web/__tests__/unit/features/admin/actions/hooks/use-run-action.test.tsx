import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '@/components/toast/state/toast.provider'
import { useRunAction } from '@/features/admin/actions'
import { call } from '@/lib/api/api.call'
import { renderWithClient } from '../../../../../support/render-with-client'
import { stubApi } from '../../../../../support/stub-api'

const LIFTED = {
  id: 4,
  kind: 'LIFTED_SUSPENSION',
  memberId: 3,
  pseudo: 'brume',
  admin: 'lune',
  doneAt: '2026-12-24T10:00:00Z',
  undoneAt: null,
  reason: null,
  suspension: null,
  detail: null,
  undoable: true,
}

function Lift() {
  const lift = useRunAction((id: number) => call('delete', '/api/admin/moderation/members/{id}/suspension', { path: { id } }))

  return (
    <button
      type='button'
      onClick={() => {
        lift.mutate(3)
      }}
    >
      Lever
    </button>
  )
}

const page = (
  <ToastProvider>
    <Lift />
  </ToastProvider>
)

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('useRunAction', () => {
  it('says what was done and takes it back when asked', async () => {
    const fetchMock = stubApi({
      'DELETE /api/admin/moderation/members/3/suspension': LIFTED,
      'POST /api/admin/moderation/actions/4/undo': null,
    })

    renderWithClient(page)
    await userEvent.click(screen.getByRole('button', { name: 'Lever' }))
    await waitFor(() => {
      expect(screen.getByRole('status')).toHaveTextContent('brume : suspension levée')
    })

    await userEvent.click(screen.getByRole('button', { name: 'Annuler' }))
    await waitFor(() => {
      expect(screen.getByRole('status')).toHaveTextContent('Action annulée')
    })
    expect(fetchMock).toHaveBeenCalledTimes(2)
  })

  it('offers no way back from what cannot be undone', async () => {
    stubApi({ 'DELETE /api/admin/moderation/members/3/suspension': { ...LIFTED, undoable: false } })
    renderWithClient(page)
    await userEvent.click(screen.getByRole('button', { name: 'Lever' }))

    expect(await screen.findByText('brume : suspension levée')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Annuler' })).not.toBeInTheDocument()
  })

  it('shows the reason of a refusal', async () => {
    stubApi({
      'DELETE /api/admin/moderation/members/3/suspension': Response.json({ message: 'Ce membre n’est pas suspendu.' }, { status: 409 }),
    })
    renderWithClient(page)
    await userEvent.click(screen.getByRole('button', { name: 'Lever' }))

    expect(await screen.findByText('Ce membre n’est pas suspendu.')).toBeInTheDocument()
  })
})
