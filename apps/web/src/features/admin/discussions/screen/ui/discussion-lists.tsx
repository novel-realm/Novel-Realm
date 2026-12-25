import { t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { TabBar } from '@/components/tab-bar/ui/tab-bar'
import { PageRegion } from '@/features/admin/frame'
import { ChapterTable } from '@/features/admin/novels'
import { useScope } from '@/features/admin/scope'
import type { ApiResponse } from '@/lib/api/api.call'
import { messagesQuery } from '../../messages/hooks/messages.queries'
import { chaptersQuery } from '../hooks/discussions.queries'
import { DiscussedNovels } from './discussed-novels'
import { PeriodMessages } from './period-messages'
import { Writers } from './writers'

type View = 'messages' | 'chapters' | 'novels' | 'members'
type Discussions = ApiResponse<'/api/admin/insight/discussions', 'get'>

/** What was written, message by message, then by chapter, by novel and by member. */
export function DiscussionLists({ novels, members }: Readonly<Pick<Discussions, 'novels' | 'members'>>) {
  const { days, group } = useScope()
  const [view, setView] = useState<View>('messages')
  const messages = useQuery(messagesQuery({ days, group, page: 0, size: 1 }))
  const chapters = useQuery(chaptersQuery({ days, group }))

  return (
    <div className='mt-3.5'>
      <TabBar
        label={t`Discussions to see`}
        tabs={[
          { id: 'messages', label: 'Messages', count: messages.data?.total },
          { id: 'chapters', label: t`By chapter`, count: chapters.data?.chapters.length },
          { id: 'novels', label: t`By novel`, count: novels.length },
          { id: 'members', label: t`By member`, count: members.length },
        ]}
        value={view}
        onChange={setView}
      />
      {view === 'messages' && <PeriodMessages />}
      {view === 'chapters' && <PageRegion read={chapters}>{(read) => <ChapterTable chapters={read.chapters} hasNovel />}</PageRegion>}
      {view === 'novels' && <DiscussedNovels novels={novels} />}
      {view === 'members' && <Writers writers={members} />}
    </div>
  )
}
