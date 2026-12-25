import { t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { TabBar } from '@/components/tab-bar/ui/tab-bar'
import { MemberMessages } from '@/features/admin/discussions'
import type { MemberDetail } from '../../detail/types/member-detail.types'
import { memberActionsQuery } from '../hooks/member-actions.queries'
import { MemberLog } from './member-log'
import { MemberNovels } from './member-novels'

type View = 'novels' | 'messages' | 'log'

/** Everything a member read and wrote since they joined, and what the team did about them. */
export function MemberHistory({ detail }: Readonly<{ detail: MemberDetail }>) {
  const { id, privateProfile } = detail.member
  const [view, setView] = useState<View>('novels')
  const log = useQuery(memberActionsQuery(id, 0, 1))

  return (
    <div className='mt-3.5'>
      <TabBar
        label={t`History`}
        tabs={[
          { id: 'novels', label: t`Novels`, count: detail.novels.length },
          { id: 'messages', label: t`Public messages`, count: detail.writtenMessages },
          { id: 'log', label: t`Moderation`, count: log.data?.total },
        ]}
        value={view}
        onChange={setView}
      >
        {privateProfile ? <span className='text-muted-foreground max-[680px]:pt-2'>{t`Private profile: titles hidden`}</span> : undefined}
      </TabBar>
      {view === 'novels' && <MemberNovels novels={detail.novels} />}
      {view === 'messages' && <MemberMessages memberId={id} />}
      {view === 'log' && <MemberLog memberId={id} />}
    </div>
  )
}
