import { t } from '@lingui/core/macro'
import { perLanguage } from '../i18n/intl.helpers'

const DAY_MS = 86_400_000
const DAYS_TOLD_IN_WORDS = 7

const shortDay = perLanguage((locale) => new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'short', timeZone: 'UTC' }))
const longDay = perLanguage(
  (locale) => new Intl.DateTimeFormat(locale, { weekday: 'long', day: 'numeric', month: 'long', timeZone: 'UTC' }),
)
const fullDate = perLanguage((locale) => new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'long', year: 'numeric' }))
const localDay = perLanguage((locale) => new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'short' }))
const moment = perLanguage(
  (locale) => new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }),
)

function startOfLocalDay(date: Date): number {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate()).getTime()
}

/** The day `offset` days after a day of the API, both written `2026-12-24`. */
export function addDays(day: string, offset: number): string {
  return new Date(Date.parse(day) + offset * DAY_MS).toISOString().slice(0, 'yyyy-mm-dd'.length)
}

/** « 24 Dec », for a day of the API, which has no time zone. */
export function formatDay(day: string): string {
  return shortDay().format(new Date(day))
}

/** « Thursday 24 December », for a day of the API. */
export function formatLongDay(day: string): string {
  return longDay().format(new Date(day))
}

/** « 24 December 2026 », in the time zone of the browser. */
export function formatDate(instant: string): string {
  return fullDate().format(new Date(instant))
}

/** « 24 Dec », in the time zone of the browser. */
export function formatShortDate(instant: string): string {
  return localDay().format(new Date(instant))
}

/** « 24 Dec, 21:05 », in the time zone of the browser. */
export function formatMoment(instant: string): string {
  return moment().format(new Date(instant))
}

/** « Today », « Yesterday », « 5 days ago », then the day once a week has passed. */
export function formatAgo(instant: string, now: Date = new Date()): string {
  const date = new Date(instant)
  const days = Math.round((startOfLocalDay(now) - startOfLocalDay(date)) / DAY_MS)

  if (days <= 0) return t`Today`

  if (days === 1) return t`Yesterday`

  return days < DAYS_TOLD_IN_WORDS ? t`${days} days ago` : localDay().format(date)
}
