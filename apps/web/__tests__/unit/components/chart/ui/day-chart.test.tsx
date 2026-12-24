import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { DayChart } from '@/components/chart/ui/day-chart'

function chart(values: readonly number[], options: Partial<Parameters<typeof DayChart>[0]> = {}) {
  return render(
    <DayChart
      label='Lecteurs par jour'
      from='2026-12-22'
      values={values}
      previous={[]}
      trackedSince='2026-12-23'
      form='bars'
      unit='count'
      {...options}
    />,
  )
}

describe('DayChart', () => {
  it('reads day by day with the arrows, from the day still running', async () => {
    chart([0, 4, 7])
    await userEvent.tab()
    await userEvent.keyboard('{ArrowLeft}')

    expect(screen.getByRole('status')).toHaveTextContent('jeudi 24 décembre, en cours7')

    await userEvent.keyboard('{ArrowLeft}')
    expect(screen.getByRole('status')).toHaveTextContent('mercredi 23 décembre4')
  })

  it('tells a day nothing was kept of from a day without readers', async () => {
    chart([0, 0, 7])
    await userEvent.tab()
    await userEvent.keyboard('{ArrowRight}')
    expect(screen.getByRole('status')).toHaveTextContent('Pas enregistré')

    await userEvent.keyboard('{ArrowRight}')
    expect(screen.getByRole('status')).toHaveTextContent('mercredi 23 décembre0')
  })

  it('sets the same day of the period before beside the day under the pointer', async () => {
    chart([1, 4, 7], { form: 'lines', previous: [2, 3, 5] })
    await userEvent.pointer({ target: screen.getByRole('img', { name: 'Lecteurs par jour' }), coords: { clientX: 9999, clientY: 20 } })

    expect(screen.getByRole('status')).toHaveTextContent('lundi 21 décembre5')

    await userEvent.unhover(screen.getByRole('img', { name: 'Lecteurs par jour' }))
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('says when there is nothing to draw, and when nothing is recorded yet', () => {
    const { unmount } = chart([0, 0, 0])

    expect(screen.getByText('Rien sur la période')).toBeInTheDocument()
    unmount()

    chart([0, 0, 0], { trackedSince: null })
    expect(screen.getByText('Pas encore enregistré')).toBeInTheDocument()
  })
})
