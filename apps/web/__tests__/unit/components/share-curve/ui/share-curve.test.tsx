import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { ShareCurve } from '@/components/share-curve/ui/share-curve'

describe('ShareCurve', () => {
  it('reads the days one by one with the arrows of the keyboard', async () => {
    render(<ShareCurve label='Encore là' shares={[1, 0.6, 0.45]} nameDay={(day) => `Jour ${String(day)}`} />)

    await userEvent.tab()
    await userEvent.keyboard('{ArrowRight}{ArrowRight}')

    expect(screen.getByRole('img', { name: 'Encore là' })).toHaveFocus()
    expect(screen.getByRole('status')).toHaveTextContent(/Jour 1\s*60\s%/)
  })
})
