import { changeInPercent, formatShare } from '@/lib/format/numbers.formatters'

interface ChangeProps {
  total: number
  previous: number | null
}

/** « +12% » in green or « −8% » in red; nothing when the period before is unknown or too small to compare. */
export function Change({ total, previous }: Readonly<ChangeProps>) {
  const change = changeInPercent(total, previous)

  if (change === null) return null

  if (change === 0) return <span>{formatShare(0)}</span>

  return change > 0 ? (
    <span className='text-success'>{`+${formatShare(change / 100)}`}</span>
  ) : (
    <span className='text-destructive'>{`−${formatShare(-change / 100)}`}</span>
  )
}
