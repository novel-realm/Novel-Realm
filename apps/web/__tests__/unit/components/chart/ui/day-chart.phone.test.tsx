import { render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { DayChart } from '@/components/chart/ui/day-chart'

function stubScreen(isPhone: boolean) {
  vi.stubGlobal('matchMedia', () => Object.assign(new EventTarget(), { matches: isPhone }))
}

function renderChart(height?: number) {
  render(
    <DayChart
      label='Lecteurs par jour'
      from='2026-12-22'
      values={[3, 5, 2]}
      previous={[]}
      trackedSince='2026-12-01'
      form='bars'
      unit='count'
      height={height}
    />,
  )

  return screen.getByRole('img', { name: 'Lecteurs par jour' })
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('the height of DayChart', () => {
  it('is the one asked for on a wide screen', () => {
    stubScreen(false)

    expect(renderChart(400)).toHaveStyle({ height: '400px' })
  })

  it('leaves room for the rest of the page on a phone', () => {
    stubScreen(true)

    expect(renderChart(400)).toHaveStyle({ height: '220px' })
  })
})
