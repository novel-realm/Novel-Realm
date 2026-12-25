import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { MetricBoard, metricItems, type Metric } from '@/features/admin/metrics'

const PERIOD = { days: 7, from: '2026-12-18', to: '2026-12-24' } as const
const HOUR = 3_600_000

const READERS: Metric = {
  kind: 'READERS',
  total: 12,
  previousTotal: 10,
  daily: [1, 2, 3, 4, 5, 6, 7],
  previousDaily: [1, 1, 1, 1, 1, 1, 1],
  trackedSince: '2026-12-01',
}

const TIME: Metric = {
  kind: 'READING_TIME',
  total: 3 * HOUR,
  previousTotal: null,
  daily: [0, 0, 0, 0, HOUR, HOUR, HOUR],
  previousDaily: [],
  trackedSince: '2026-12-22',
}

describe('MetricBoard', () => {
  it('sets each figure beside the period before, or says since when it is known', () => {
    render(<MetricBoard items={metricItems([READERS, TIME])} period={PERIOD} />)

    expect(screen.getByRole('button', { name: /Lecteurs/ })).toHaveTextContent('Lecteurs12+20 % contre 10')
    expect(screen.getByRole('button', { name: /Temps lu/ })).toHaveTextContent('Temps lu3 h 00Depuis le 22 déc.')
  })

  it('draws the figure that is chosen', async () => {
    render(<MetricBoard items={metricItems([READERS, TIME])} period={PERIOD} />)
    expect(screen.getByRole('img', { name: 'Lecteurs par jour, sur 7 jours' })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: /Temps lu/ }))
    expect(screen.getByRole('img', { name: 'Temps lu par jour, sur 7 jours' })).toBeInTheDocument()
  })

  it('compares day by day in a line, when the period before is known', async () => {
    render(<MetricBoard items={metricItems([READERS, TIME])} period={PERIOD} />)
    await userEvent.click(screen.getByRole('button', { name: 'Courbe' }))
    expect(screen.getByText('7 jours d’avant')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: /Temps lu/ }))
    expect(screen.queryByText('7 jours d’avant')).not.toBeInTheDocument()
  })

  it('says so when nothing is recorded yet', () => {
    render(<MetricBoard items={metricItems([{ ...TIME, total: 0, daily: [0, 0, 0, 0, 0, 0, 0], trackedSince: null }])} period={PERIOD} />)

    expect(screen.getByRole('button', { name: /Temps lu/ })).toHaveTextContent('Aucune donnée')
  })
})
