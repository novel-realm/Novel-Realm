import { t } from '@lingui/core/macro'
import { formatMoment } from '@/lib/dates/dates.formatters'
import { perLanguage } from '@/lib/i18n/intl.helpers'

const time = perLanguage((locale) => new Intl.DateTimeFormat(locale, { hour: '2-digit', minute: '2-digit' }))

/** « Today, 21:08 », then « 23 Dec, 17:12 », in the time zone of the browser. */
export function formatDoneAt(instant: string, now: Date = new Date()): string {
  const date = new Date(instant)

  if (date.toDateString() !== now.toDateString()) return formatMoment(instant)

  const hour = time().format(date)

  return t`Today, ${hour}`
}
