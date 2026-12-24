import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { GroupFilter, PeriodFilter, ScopeProvider, useScope } from '@/features/admin/scope'

function Chosen() {
  const { days, group } = useScope()

  return <p>{`${String(days)} ${group}`}</p>
}

describe('the filters of the figures', () => {
  it('start on every member over four weeks, and tell the page what is chosen', async () => {
    render(
      <ScopeProvider>
        <GroupFilter />
        <PeriodFilter />
        <Chosen />
      </ScopeProvider>,
    )
    expect(screen.getByText('28 ALL')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: /Période/ }))
    await userEvent.click(screen.getByRole('menuitemradio', { name: '7 derniers jours' }))
    await userEvent.click(screen.getByRole('button', { name: /Membres comptés/ }))
    await userEvent.click(screen.getByRole('menuitemradio', { name: 'Sans nous' }))

    expect(screen.getByText('7 MEMBERS')).toBeInTheDocument()
  })
})
