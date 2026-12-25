import { render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { metricItems, MetricBoard } from '@/features/admin/metrics'

const period = { from: '2026-12-22', to: '2026-12-24', days: 3 }

const readers = () =>
  metricItems([{ kind: 'READERS', total: 8, previousTotal: null, daily: [3, 5, 2], previousDaily: [], trackedSince: '2026-12-01' }])

afterEach(() => {
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

describe('a chart beside lists', () => {
  it('ends where the lists end', () => {
    vi.stubGlobal('matchMedia', (query: string) => Object.assign(new EventTarget(), { matches: query === '(width >= 1180px)' }))
    vi.spyOn(Element.prototype, 'clientWidth', 'get').mockReturnValue(400)
    vi.spyOn(Element.prototype, 'clientHeight', 'get').mockReturnValue(455)
    render(<MetricBoard items={readers()} period={period} aside={<p>À faire</p>} />)

    expect(screen.getByText('À faire')).toBeInTheDocument()
    expect(screen.getByRole('img', { name: 'Lecteurs par jour, sur 3 jours' })).toHaveStyle({ height: '400px' })
  })

  it('keeps its own height over the lists on a narrow screen', () => {
    vi.spyOn(Element.prototype, 'clientWidth', 'get').mockReturnValue(400)
    vi.spyOn(Element.prototype, 'clientHeight', 'get').mockReturnValue(455)
    render(<MetricBoard items={readers()} period={period} aside={<p>À faire</p>} />)

    expect(screen.getByRole('img', { name: 'Lecteurs par jour, sur 3 jours' })).toHaveStyle({ height: '286px' })
  })
})
