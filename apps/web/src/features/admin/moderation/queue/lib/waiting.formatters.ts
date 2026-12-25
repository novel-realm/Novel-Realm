import { t } from '@lingui/core/macro'

const MINUTE_MS = 60_000
const HOUR_MS = 60 * MINUTE_MS
const DAY_MS = 24 * HOUR_MS

/** « 12 min », « 2 h », « 3 d »: how long a case has waited. */
export function formatWaiting(since: string, now: Date = new Date()): string {
  const waited = now.getTime() - Date.parse(since)

  if (waited < HOUR_MS) {
    const minutes = String(Math.max(1, Math.floor(waited / MINUTE_MS)))

    return t`${minutes} min`
  }

  if (waited < DAY_MS) {
    const hours = String(Math.floor(waited / HOUR_MS))

    return t`${hours} h`
  }

  const days = String(Math.floor(waited / DAY_MS))

  return t`${days} d`
}
