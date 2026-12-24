import { t } from '@lingui/core/macro'
import { CellLink } from '@/components/data-table/ui/cell-link'
import { DataTable } from '@/components/data-table/ui/data-table'
import { Blank } from '@/features/admin/frame'
import type { NovelReviewResponse } from '@/lib/api/schema'
import { formatAgo } from '@/lib/dates/dates.formatters'
import { formatCount } from '@/lib/format/numbers.formatters'
import { paths } from '@/lib/routing/paths.constants'

/** What members say of a novel as a whole, newest first. */
export function ReviewTable({ reviews }: Readonly<{ reviews: readonly NovelReviewResponse[] }>) {
  return (
    <DataTable
      label={t`Reviews`}
      rows={reviews}
      rowKey={(review) => review.reviewId}
      empty={t`No review yet.`}
      columns={[
        {
          id: 'writtenAt',
          label: t`When`,
          width: '9%',
          from: 'phone',
          cell: (review) => <span className='text-muted-foreground'>{formatAgo(review.writtenAt)}</span>,
        },
        {
          id: 'pseudo',
          label: t`Member`,
          width: '11%',
          cell: (review) => <CellLink to={paths.admin.member(review.memberId)}>{review.pseudo}</CellLink>,
        },
        {
          id: 'rating',
          label: t`Rating`,
          align: 'end',
          width: '7.5%',
          cell: (review) => (
            <>
              <b className='font-semibold'>{formatCount(review.rating)}</b> <span className='text-muted-foreground'>{t`out of 5`}</span>
            </>
          ),
          sortBy: (review) => review.rating,
        },
        {
          id: 'body',
          label: t`Review`,
          cut: true,
          isApart: true,
          cell: ({ body }) =>
            body === null ? (
              <Blank />
            ) : (
              <span title={body} className='max-[680px]:whitespace-normal'>
                {body}
              </span>
            ),
        },
        {
          id: 'chapter',
          label: t`Read up to`,
          align: 'end',
          width: '13%',
          from: 'tablet',
          cell: (review) => {
            if (review.chapter === null) return <Blank />

            const chapter = formatCount(review.chapter)

            return t`ch. ${chapter}`
          },
          sortBy: (review) => review.chapter,
        },
      ]}
    />
  )
}
