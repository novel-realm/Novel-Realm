import { t } from '@lingui/core/macro'
import type { ModerationCaseDetailResponse } from '@/lib/api/schema'
import { cn } from '@/lib/styling/class-names'
import { CasePictures } from './case-pictures'

/** What was said, in order, the reported message marked among the others with its pictures. */
export function CaseThread({ open }: Readonly<{ open: ModerationCaseDetailResponse }>) {
  const [oldest] = open.reports
  // A member may write the same words twice: the place of a line is what tells it apart.
  const lines = open.thread.map((line, place) => ({ ...line, place }))

  return (
    <div className='mt-3.5 mb-2'>
      {lines.map((line) => (
        <div
          key={line.place}
          className={cn(
            'grid grid-cols-[104px_minmax(0,1fr)] gap-3.5 border-l-2 px-3 py-2.5 wrap-anywhere max-[680px]:grid-cols-1 max-[680px]:gap-px',
            line.reported && 'border-destructive bg-muted',
          )}
        >
          <b className='font-semibold'>{line.pseudo}</b>
          <div>
            <p className={cn('max-w-[75ch] whitespace-pre-line', line.body === null && 'text-muted-foreground')}>
              {line.body ?? t`No text`}
            </p>
            {line.reported && oldest !== undefined && open.images > 0 && <CasePictures reportId={oldest.id} count={open.images} />}
          </div>
        </div>
      ))}
    </div>
  )
}
