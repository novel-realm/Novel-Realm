import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { FittedRows } from '@/components/data-table/ui/fitted-rows'
import { PagedRegion } from '@/features/admin/frame'
import { useScope } from '@/features/admin/scope'
import { messagesQuery } from '../../messages/hooks/messages.queries'
import { MessageTable } from '../../messages/ui/message-table'

function MessagePages({ size }: Readonly<{ size: number }>) {
  const { days, group } = useScope()
  const [asked, setAsked] = useState({ page: 0, days, group })
  const page = asked.days === days && asked.group === group ? asked.page : 0
  const read = useQuery(messagesQuery({ days, group, page, size }))

  return (
    <PagedRegion
      read={read}
      page={page}
      pageSize={size}
      onPage={(next) => {
        setAsked({ page: next, days, group })
      }}
    >
      {({ messages }) => <MessageTable messages={messages} />}
    </PagedRegion>
  )
}

/** The messages of the period, one page asked from the API at a time. Another period or group starts from the first page. */
export function PeriodMessages() {
  return <FittedRows>{(rows) => <MessagePages key={rows} size={rows} />}</FittedRows>
}
