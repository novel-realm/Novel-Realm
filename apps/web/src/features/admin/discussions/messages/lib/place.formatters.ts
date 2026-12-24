import { t } from '@lingui/core/macro'
import { formatCount } from '@/lib/format/numbers.formatters'
import { FEED_KINDS } from '../constants/message-kinds.constants'
import type { Message } from '../types/message.types'

/** « Shadow Slave, ch. 214 », « Feed » for a message of the feed about no novel, « Hidden title » for a novel kept private. */
export function formatPlace({ kind, novelTitle, chapter }: Pick<Message, 'kind' | 'novelTitle' | 'chapter'>): string {
  if (novelTitle === null) return FEED_KINDS.has(kind) ? t`Feed` : t`Hidden title`

  if (chapter === null || chapter === 0) return novelTitle

  const chapterNumber = formatCount(chapter)

  return t`${novelTitle}, chapter ${chapterNumber}`
}
