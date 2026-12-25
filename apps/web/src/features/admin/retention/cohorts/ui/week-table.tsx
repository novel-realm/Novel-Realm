import { t } from '@lingui/core/macro'
import { useState } from 'react'
import { useFittingRows } from '@/components/data-table/hooks/use-fitting-rows'
import { pageOf } from '@/components/data-table/lib/pages.helpers'
import { TablePager } from '@/components/data-table/ui/table-pager'
import type { ApiResponse } from '@/lib/api/api.call'
import { formatDay } from '@/lib/dates/dates.formatters'
import { formatCount, formatShare } from '@/lib/format/numbers.formatters'

type RetentionWeek = ApiResponse<'/api/admin/insight/retention', 'get'>['weeks'][number]

/** How much of the colour of the series the ground of a share of 100 % takes, for its number to stay easy to read. */
const STRONGEST_GROUND = 0.58

/** A share still there, over a ground that is stronger as the share is higher. An unknown one stays empty. */
function ShareCell({ share }: Readonly<{ share: number | null }>) {
  if (share === null) return <td />

  return (
    <td className='relative border-b border-l border-background px-[9px] text-end'>
      <span aria-hidden='true' className='absolute inset-0 bg-series' style={{ opacity: share * STRONGEST_GROUND }} />
      <span className='relative'>{formatShare(share)}</span>
    </td>
  )
}

interface WeekRowsProps {
  weeks: readonly RetentionWeek[]
  /** The days the shares are read at, the same for every week. */
  days: readonly number[]
}

/** On a phone the table slides under the finger. */
function WeekRows({ weeks, days }: Readonly<WeekRowsProps>) {
  return (
    <div className='overflow-x-auto'>
      <table aria-label={t`Sign-ups still here, by week`} className='w-full table-fixed border-collapse max-[680px]:min-w-[640px]'>
        <thead>
          <tr className='h-[35px] border-b bg-muted text-end text-[13px] text-muted-foreground *:px-[9px] *:font-normal *:whitespace-nowrap'>
            <th scope='col' className='text-start max-[680px]:w-[104px]'>
              {t`Week of`}
            </th>
            <th scope='col' className='text-end'>
              {t`Sign-ups`}
            </th>
            {days.map((day) => (
              <th key={day} scope='col' className='text-end'>{t`Day ${day}`}</th>
            ))}
          </tr>
        </thead>
        <tbody>
          {weeks.map((week) => (
            <tr key={week.weekStart} className='h-[38px] border-b max-[680px]:h-11'>
              <th scope='row' className='px-[9px] text-start font-normal'>
                {formatDay(week.weekStart)}
              </th>
              <td className='px-[9px] text-end'>{formatCount(week.members)}</td>
              {week.marks.map(({ day, share }) => (
                <ShareCell key={day} share={share} />
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

/** The members who joined in the same week, as the days pass. */
export function WeekTable({ weeks }: Readonly<{ weeks: readonly RetentionWeek[] }>) {
  const [askedPage, setAskedPage] = useState(0)
  const { ref, rows } = useFittingRows()
  const size = rows ?? weeks.length
  const { page, shown } = pageOf(weeks, askedPage, size)
  const [latest] = weeks

  return (
    <div ref={ref}>
      {latest === undefined ? (
        <p className='py-[34px] text-muted-foreground'>{t`No one has signed up yet.`}</p>
      ) : (
        <WeekRows weeks={shown} days={latest.marks.map(({ day }) => day)} />
      )}
      {weeks.length > size && <TablePager page={page} pageSize={size} total={weeks.length} onPage={setAskedPage} />}
    </div>
  )
}
