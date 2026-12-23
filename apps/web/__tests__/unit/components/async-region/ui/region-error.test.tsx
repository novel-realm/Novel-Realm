import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { RegionError } from '@/components/async-region/ui/region-error'

describe('RegionError', () => {
  it('announces the failure and tries again when asked to', async () => {
    const onRetry = vi.fn()

    render(<RegionError message='Le serveur ne répond pas.' onRetry={onRetry} />)
    await userEvent.click(screen.getByRole('button', { name: 'Réessayer' }))

    expect(screen.getByRole('alert')).toHaveTextContent('Le serveur ne répond pas.')
    expect(onRetry).toHaveBeenCalledOnce()
  })

  it('offers no retry when there is nothing to try again', () => {
    render(<RegionError message='Le serveur ne répond pas.' />)

    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })
})
