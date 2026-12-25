import { formatCount, formatDuration } from '@/lib/format/numbers.formatters'
import { Blank } from './blank'

/** A count in a table, where a zero says nothing. */
export function QuietCount({ value }: Readonly<{ value: number }>) {
  return value === 0 ? <Blank /> : formatCount(value)
}

/** A time in a table, where none says nothing. */
export function QuietDuration({ milliseconds }: Readonly<{ milliseconds: number }>) {
  return milliseconds === 0 ? <Blank /> : formatDuration(milliseconds)
}
