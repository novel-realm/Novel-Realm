import { i18n } from '@lingui/core'
import { t } from '@lingui/core/macro'
import { formatAgo } from '@/lib/dates/dates.formatters'
import { KIND_LABELS } from '../constants/message-kinds.constants'
import { formatPlace } from '../lib/place.formatters'
import type { Message } from '../types/message.types'

interface MessageCellProps {
  message: Message
}

export function MessageAge({ message }: Readonly<MessageCellProps>) {
  return <span className='text-muted-foreground'>{formatAgo(message.writtenAt)}</span>
}

/** The words of a message on one line, whole under the pointer; a phone, which has none, wraps them. */
export function MessageBody({ message }: Readonly<MessageCellProps>) {
  if (message.hidden) return <span className='text-muted-foreground'>{t`Hidden`}</span>

  if (message.body === null) return <span className='text-muted-foreground'>{t`No text`}</span>

  return (
    <span title={message.body} className='wrap-anywhere max-[680px]:whitespace-normal'>
      {message.body}
    </span>
  )
}

/** Where a message was written, with the rating of a review and the mark of a spoiler. */
export function MessageType({ message }: Readonly<MessageCellProps>) {
  const rating = message.rating === null ? null : String(message.rating)
  const marks = [
    rating === null ? null : t`${rating} out of 5`,
    message.spoiler ? t({ message: 'spoiler', context: 'message mark' }) : null,
  ]

  return (
    <>
      {i18n.t(KIND_LABELS[message.kind])} <span className='text-muted-foreground'>{marks.filter((mark) => mark !== null).join(', ')}</span>
    </>
  )
}

export function MessagePlace({ message }: Readonly<MessageCellProps>) {
  return <span className='text-muted-foreground'>{formatPlace(message)}</span>
}
