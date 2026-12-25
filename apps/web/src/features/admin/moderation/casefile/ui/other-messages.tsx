import { useQuery } from '@tanstack/react-query'
import { t } from '@lingui/core/macro'
import type { Column } from '@/components/data-table/types/data-table.types'
import { DataTable } from '@/components/data-table/ui/data-table'
import { PageRegion } from '@/features/admin/frame'
import type { ModerationCaseResponse, WrittenMessageResponse } from '@/lib/api/schema'
import { formatAgo } from '@/lib/dates/dates.formatters'
import { lastMessagesQuery } from '../hooks/other-messages.queries'
import { formatMessagePlace } from '../lib/case-place.formatters'

const SHOWN = 8

const columns = (): readonly Column<WrittenMessageResponse>[] => [
  {
    id: 'when',
    label: t`When`,
    width: '130px',
    cell: (message) => <span className='text-muted-foreground'>{formatAgo(message.writtenAt)}</span>,
  },
  {
    id: 'message',
    label: t`Message`,
    cut: true,
    cell: (message) => (
      <>
        {message.hidden && <span className='text-muted-foreground'>{t`Hidden:`} </span>}
        {message.body ?? <span className='text-muted-foreground'>{t`No text`}</span>}
      </>
    ),
  },
  {
    id: 'place',
    label: t`Where`,
    width: '36%',
    cut: true,
    from: 'phone',
    cell: (message) => <span className='text-muted-foreground'>{formatMessagePlace(message)}</span>,
  },
]

/** What the member wrote elsewhere in public, to tell a slip from a habit. */
export function OtherMessages({ summary }: Readonly<{ summary: ModerationCaseResponse }>) {
  const messages = useQuery(lastMessagesQuery(summary.memberId))
  const { pseudo } = summary

  return (
    <PageRegion read={messages}>
      {(page) => (
        <DataTable
          label={t`Other messages by ${pseudo}`}
          columns={columns()}
          rows={page.messages.filter((message) => message.body === null || message.body !== summary.excerpt).slice(0, SHOWN)}
          rowKey={(message) => `${message.kind}-${String(message.id)}`}
          empty={t`No other message.`}
        />
      )}
    </PageRegion>
  )
}
