import { t } from '@lingui/core/macro'
import { Blank } from '@/features/admin/frame'
import type { Member } from '../types/member.types'

/** The novel a member last read, unless they read none or keep it to themselves. */
export function LastNovel({ member }: Readonly<{ member: Member }>) {
  if (!member.opened) return <span className='text-muted-foreground'>{t`Never read`}</span>

  if (member.privateProfile) return <span className='text-muted-foreground'>{t`Private profile`}</span>

  return member.lastNovelTitle ?? <Blank />
}
