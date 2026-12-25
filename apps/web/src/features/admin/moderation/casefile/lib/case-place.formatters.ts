import { t } from '@lingui/core/macro'
import type { ModerationCaseDetailResponse, WrittenMessageResponse } from '@/lib/api/schema'
import { formatCount } from '@/lib/format/numbers.formatters'

type Placed = Pick<ModerationCaseDetailResponse, 'novelTitle' | 'chapter'>

/** Chapter 0 is one the server does not know. */
function inNovel({ novelTitle, chapter }: Placed, place: (novelTitle: string, number: string) => string): string | null {
  if (novelTitle === null) return null

  return chapter === null || chapter === 0 ? novelTitle : place(novelTitle, formatCount(chapter))
}

const inChapter = (novelTitle: string, number: string) => t`${novelTitle}, chapter ${number}`
const inShortChapter = (novelTitle: string, number: string) => t`${novelTitle}, ch. ${number}`

/** « Shadow Slave, chapter 214 », « Post by Mirobole », « Sent to Petitchat »: where what is reported stands. */
export function formatCasePlace(open: ModerationCaseDetailResponse): string {
  const [first] = open.thread
  const [report] = open.reports

  switch (open.summary.kind) {
    case 'MEMBER':
      return t`Username, picture and bio`
    case 'MESSAGE':
    case 'CONVERSATION': {
      if (report === undefined) return t`Private conversation`

      const { pseudo } = report

      return open.summary.kind === 'MESSAGE' ? t`Sent to ${pseudo}` : t`With ${pseudo}`
    }

    case 'REPLY': {
      if (first === undefined || first.reported) return t`Deleted post`

      const { pseudo } = first

      return t`Post by ${pseudo}`
    }

    case 'POST':
      return inNovel(open, inChapter) ?? t`No novel`
    default:
      return inNovel(open, inChapter) ?? t`Unknown novel`
  }
}

/** « Shadow Slave, ch. 214 », « Feed » for a message of the feed about no novel, « Hidden title » for a novel kept private. */
export function formatMessagePlace(message: WrittenMessageResponse): string {
  const isInFeed = message.kind === 'POST' || message.kind === 'REPLY'

  return inNovel(message, inShortChapter) ?? (isInFeed ? t`Feed` : t`Hidden title`)
}
