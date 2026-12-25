import { changeInPercent } from '@/lib/format/numbers.formatters'
import { Change } from './change'

interface ChangeCellProps {
  total: number
  previous: number | null
}

/** A change in the column of a table: a dash where the period before says nothing. */
export function ChangeCell({ total, previous }: Readonly<ChangeCellProps>) {
  return (
    <span className='text-muted-foreground'>
      {changeInPercent(total, previous) === null ? '—' : <Change total={total} previous={previous} />}
    </span>
  )
}
