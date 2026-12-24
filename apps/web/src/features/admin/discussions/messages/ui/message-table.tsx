import { t } from '@lingui/core/macro'
import type { Column } from '@/components/data-table/types/data-table.types'
import { CellLink } from '@/components/data-table/ui/cell-link'
import { DataTable } from '@/components/data-table/ui/data-table'
import { paths } from '@/lib/routing/paths.constants'
import type { Message } from '../types/message.types'
import { HideMessageButton } from './hide-message-button'
import { MessageAge, MessageBody, MessagePlace, MessageType } from './message-cells'

const briefColumns = (): readonly Column<Message>[] => [
  { id: 'writtenAt', label: t`When`, width: '110px', from: 'phone', cell: (message) => <MessageAge message={message} /> },
  {
    id: 'pseudo',
    label: t`Member`,
    cut: true,
    width: '112px',
    cell: (message) => <CellLink to={paths.admin.member(message.memberId)}>{message.pseudo}</CellLink>,
  },
  { id: 'body', label: t`Message`, cut: true, cell: (message) => <MessageBody message={message} /> },
]

const columns = (): readonly Column<Message>[] => [
  ...briefColumns(),
  { id: 'kind', label: t`Type`, width: '150px', from: 'tablet', cell: (message) => <MessageType message={message} /> },
  { id: 'place', label: t`Where`, cut: true, width: '28%', from: 'phone', cell: (message) => <MessagePlace message={message} /> },
  {
    id: 'hide',
    label: '',
    align: 'end',
    width: '80px',
    cell: (message) => !message.hidden && <HideMessageButton message={message} />,
  },
]

interface MessageTableProps {
  messages: readonly Message[]
  /** Beside another list: when, who and what, without the place nor the way to hide it. */
  isBrief?: boolean | undefined
}

/** What members wrote for the others to read. */
export function MessageTable({ messages, isBrief = false }: Readonly<MessageTableProps>) {
  return (
    <DataTable
      label={t`Messages`}
      rows={messages}
      pageSize={messages.length}
      rowKey={(message) => `${message.kind}-${String(message.id)}`}
      columns={isBrief ? briefColumns() : columns()}
      isPlain={isBrief}
      empty={t`No messages.`}
    />
  )
}
