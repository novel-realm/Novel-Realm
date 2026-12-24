import { t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import type { Column } from '@/components/data-table/types/data-table.types'
import { DataTable } from '@/components/data-table/ui/data-table'
import { FittedRows } from '@/components/data-table/ui/fitted-rows'
import { PagedRegion } from '@/features/admin/frame'
import { messagesQuery } from '../hooks/messages.queries'
import type { Message } from '../types/message.types'
import { MessageAge, MessageBody, MessagePlace, MessageType } from './message-cells'

const columns = (): readonly Column<Message>[] => [
  { id: 'writtenAt', label: t`When`, width: '110px', cell: (message) => <MessageAge message={message} /> },
  { id: 'body', label: t`Message`, cut: true, cell: (message) => <MessageBody message={message} /> },
  { id: 'kind', label: t`Type`, width: '150px', from: 'tablet', cell: (message) => <MessageType message={message} /> },
  { id: 'place', label: t`Where`, cut: true, width: '32%', from: 'phone', cell: (message) => <MessagePlace message={message} /> },
]

function MessagePages({ memberId, size }: Readonly<{ memberId: number; size: number }>) {
  const [page, setPage] = useState(0)
  const read = useQuery(messagesQuery({ memberId, page, size }))

  return (
    <PagedRegion read={read} page={page} pageSize={size} onPage={setPage}>
      {({ messages }) => (
        <DataTable
          label={t`Member messages`}
          rows={messages}
          pageSize={size}
          rowKey={(message) => `${message.kind}-${String(message.id)}`}
          columns={columns()}
          empty={t`Nothing written.`}
        />
      )}
    </PagedRegion>
  )
}

/** Everything a member wrote for the others to read, whatever the period. */
export function MemberMessages({ memberId }: Readonly<{ memberId: number }>) {
  return <FittedRows>{(rows) => <MessagePages key={rows} memberId={memberId} size={rows} />}</FittedRows>
}
