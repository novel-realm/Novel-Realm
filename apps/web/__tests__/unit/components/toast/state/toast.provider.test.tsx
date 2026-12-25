import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { useToast } from '@/components/toast/hooks/use-toast'
import type { Toast } from '@/components/toast/state/toast.context'
import { ToastProvider } from '@/components/toast/state/toast.provider'

function Trigger({ toast }: Readonly<{ toast: Toast }>) {
  const show = useToast()

  return (
    <button
      type='button'
      onClick={() => {
        show(toast)
      }}
    >
      Masquer
    </button>
  )
}

afterEach(() => {
  vi.useRealTimers()
})

describe('ToastProvider', () => {
  it('says what was done and lets it be undone', async () => {
    const onSelect = vi.fn()

    render(<Trigger toast={{ message: 'Message masqué', action: { label: 'Annuler', onSelect } }} />, { wrapper: ToastProvider })
    await userEvent.click(screen.getByRole('button', { name: 'Masquer' }))
    expect(screen.getByRole('status')).toHaveTextContent('Message masqué')

    await userEvent.click(screen.getByRole('button', { name: 'Annuler' }))
    expect(onSelect).toHaveBeenCalledOnce()
    expect(screen.getByRole('status')).toBeEmptyDOMElement()
  })

  it('leaves by itself', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    render(<Trigger toast={{ message: 'Message masqué' }} />, { wrapper: ToastProvider })
    await userEvent.click(screen.getByRole('button', { name: 'Masquer' }))
    act(() => {
      vi.advanceTimersByTime(10_000)
    })

    expect(screen.getByRole('status')).toBeEmptyDOMElement()
  })
})
