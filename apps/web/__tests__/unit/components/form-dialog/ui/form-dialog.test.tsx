import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { FormDialog } from '@/components/form-dialog/ui/form-dialog'
import { FormField } from '@/components/form-field/ui/form-field'

describe('FormDialog', () => {
  it('sends the form with Enter, and says why it failed', async () => {
    const onSubmit = vi.fn()

    render(
      <FormDialog
        title='Renommer'
        description='Le membre garde tout.'
        submitLabel='Valider'
        isPending={false}
        error='Ce pseudo est pris.'
        onSubmit={onSubmit}
        onClose={vi.fn()}
      >
        <FormField label='Nouveau pseudo'>
          <input />
        </FormField>
      </FormDialog>,
    )
    await userEvent.type(screen.getByLabelText('Nouveau pseudo'), 'lune{Enter}')

    expect(onSubmit).toHaveBeenCalledOnce()
    expect(screen.getByRole('dialog', { name: 'Renommer' })).toHaveAccessibleDescription('Le membre garde tout.')
    expect(screen.getByRole('alert')).toHaveTextContent('Ce pseudo est pris.')
  })

  it('closes without sending', async () => {
    const onSubmit = vi.fn()
    const onClose = vi.fn()

    render(<FormDialog title='Suspendre' description='' submitLabel='Suspendre' isPending={false} onSubmit={onSubmit} onClose={onClose} />)
    await userEvent.click(screen.getByRole('button', { name: 'Annuler' }))
    await userEvent.keyboard('{Escape}')

    expect(onClose).toHaveBeenCalledTimes(2)
    expect(onSubmit).not.toHaveBeenCalled()
  })
})
