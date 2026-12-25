import { describe, expect, it } from 'vitest'
import { axisTicks, formatTick, labelledDays } from '@/components/chart/lib/axis.helpers'

const MINUTE = 60_000
const HOUR = 60 * MINUTE

describe('axisTicks', () => {
  it.each([
    [0, [0, 1]],
    [3, [0, 1, 2, 3]],
    [65, [0, 20, 40, 60, 80]],
    [1000, [0, 250, 500, 750, 1000]],
  ])('covers a count of %i with round steps', (highest, ticks) => {
    expect(axisTicks(highest, 'count')).toEqual(ticks)
  })

  it('steps on round minutes and hours for a time', () => {
    expect(axisTicks(0, 'duration')).toEqual([0, 1, 2, 3, 4].map((minutes) => minutes * MINUTE))
    expect(axisTicks(7 * HOUR, 'duration')).toEqual([0, 2, 4, 6, 8].map((hours) => hours * HOUR))
  })

  it('still covers a time longer than its longest step', () => {
    const ticks = axisTicks(900 * HOUR, 'duration')

    expect(ticks.at(-1)).toBeGreaterThanOrEqual(900 * HOUR)
    expect(ticks.length).toBeLessThanOrEqual(5)
  })
})

describe('the names of the axes', () => {
  it('writes whole hours without their minutes', () => {
    expect(formatTick(0, 'duration')).toBe('0')
    expect(formatTick(2 * HOUR, 'duration')).toBe('2\u00a0h')
    expect(formatTick(90 * MINUTE, 'duration')).toBe('1\u00a0h\u00a030')
    expect(formatTick(1500, 'count')).toBe('1\u202f500')
  })

  it('dates the last day and leaves room between the others', () => {
    expect(labelledDays(28, 336)).toEqual([27, 20, 13, 6])
    expect(labelledDays(7, 1200)).toEqual([6, 5, 4, 3, 2, 1, 0])
  })
})
