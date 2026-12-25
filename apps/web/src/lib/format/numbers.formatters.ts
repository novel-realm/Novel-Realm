import { perLanguage } from '../i18n/intl.helpers'

const MINUTE_MS = 60_000
const HOUR_MINUTES = 60
const HOURS_WITHOUT_MINUTES = 100
const PERCENT = 100

/** Under this many, a change in percent says more about chance than about the app. */
const LEAST_COMPARED = 5

const integer = perLanguage((locale) => new Intl.NumberFormat(locale, { maximumFractionDigits: 0 }))
const decimal = perLanguage((locale) => new Intl.NumberFormat(locale, { minimumFractionDigits: 1, maximumFractionDigits: 1 }))
const percent = perLanguage((locale) => new Intl.NumberFormat(locale, { style: 'percent', maximumFractionDigits: 0 }))

/** « 1,234 », as the language in use writes it. */
export function formatCount(value: number): string {
  return integer().format(value)
}

/** « 4.3 », such as a mean rating. */
export function formatDecimal(value: number): string {
  return decimal().format(value)
}

/** « 42% », for a share between 0 and 1. */
export function formatShare(share: number): string {
  return percent().format(share)
}

/** « 45 min », « 2 h 05 », « 1,240 h », for a time in milliseconds. */
export function formatDuration(milliseconds: number): string {
  const minutes = Math.round(milliseconds / MINUTE_MS)

  if (minutes === 0) return milliseconds > 0 ? '<\u00a01\u00a0min' : '0\u00a0min'

  if (minutes < HOUR_MINUTES) return `${String(minutes)}\u00a0min`

  const hours = Math.floor(minutes / HOUR_MINUTES)

  if (hours >= HOURS_WITHOUT_MINUTES) return `${formatCount(minutes / HOUR_MINUTES)}\u00a0h`

  return `${String(hours)}\u00a0h\u00a0${String(minutes % HOUR_MINUTES).padStart(2, '0')}`
}

/** The change from one period to the next, in whole percent; null when the first is too small to compare. */
export function changeInPercent(total: number, previous: number | null, least = LEAST_COMPARED): number | null {
  if (previous === null || previous < least) return null

  return Math.round(((total - previous) / previous) * PERCENT)
}

/** The share a part takes of a whole, 0 when the whole is empty. */
export function shareOf(part: number, whole: number): number {
  return whole === 0 ? 0 : part / whole
}
