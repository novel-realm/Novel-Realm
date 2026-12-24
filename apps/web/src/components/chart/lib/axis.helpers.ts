import { formatCount, formatDuration } from '@/lib/format/numbers.formatters'
import type { ChartUnit } from '../types/chart.types'

const MOST_STEPS = 4
const MINUTE_MS = 60_000
const HOUR_MS = 60 * MINUTE_MS
const DURATION_STEPS = [1, 2, 5, 10, 15, 30, 60, 120, 180, 300, 600, 1200, 1800, 3000, 6000].map((minutes) => minutes * MINUTE_MS)
const COUNT_FACTORS = [1, 2, 2.5, 5, 10]

function countStep(highest: number): number {
  const power = 10 ** Math.floor(Math.log10(Math.max(highest, 1) / 3))
  const steps = COUNT_FACTORS.map((factor) => factor * power)

  return Math.max(1, steps.find((step) => Number.isInteger(step) && highest / step <= MOST_STEPS) ?? 1)
}

function durationStep(highest: number): number {
  const largest = DURATION_STEPS.at(-1) ?? HOUR_MS

  return DURATION_STEPS.find((step) => highest / step <= MOST_STEPS) ?? Math.ceil(highest / MOST_STEPS / largest) * largest
}

/** The values the axis names, from 0 to the first one at or above the highest value. */
export function axisTicks(highest: number, unit: ChartUnit): number[] {
  const least = unit === 'duration' ? MOST_STEPS * MINUTE_MS : 1
  const reached = Math.max(highest, least)
  const step = unit === 'duration' ? durationStep(reached) : countStep(reached)

  return Array.from({ length: Math.ceil(reached / step) + 1 }, (_, index) => index * step)
}

export function formatTick(value: number, unit: ChartUnit): string {
  if (unit === 'count') return formatCount(value)

  if (value === 0) return '0'

  return value % HOUR_MS === 0 ? `${formatCount(value / HOUR_MS)}\u00a0h` : formatDuration(value)
}

/** Which of `count` days carry their date, the last one always, `room` pixels apart at least. */
export function labelledDays(count: number, plotWidth: number, room = 84): number[] {
  const every = Math.max(1, Math.ceil(count / Math.max(2, Math.floor(plotWidth / room))))

  return Array.from({ length: Math.ceil(count / every) }, (_, index) => count - 1 - index * every)
}
