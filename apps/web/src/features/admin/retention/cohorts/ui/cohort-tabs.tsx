import { i18n } from '@lingui/core'
import { msg, t } from '@lingui/core/macro'
import { useState } from 'react'
import { TabBar } from '@/components/tab-bar/ui/tab-bar'
import type { ApiResponse } from '@/lib/api/api.call'
import { formatLanguage, formatSource } from '@/lib/format/sources.formatters'
import { GroupTable } from './group-table'
import { WeekTable } from './week-table'

const TABS = [
  { id: 'weeks', label: msg`By sign-up week` },
  { id: 'novels', label: msg`By first novel` },
  { id: 'sources', label: msg`By source` },
  { id: 'languages', label: msg`By language` },
] as const

const nameNovel = (title: string | null) => title ?? t`Nothing opened`

const nameSource = (key: string | null) => (key === null ? t`Nothing opened` : formatSource(key))

/** Who stays, by the week they joined or the way they started. */
export function CohortTabs({ retention }: Readonly<{ retention: ApiResponse<'/api/admin/insight/retention', 'get'> }>) {
  const [shown, setShown] = useState<(typeof TABS)[number]['id']>('weeks')

  return (
    <>
      <TabBar label={t`Who stays`} tabs={TABS.map(({ id, label }) => ({ id, label: i18n.t(label) }))} value={shown} onChange={setShown}>
        <span className='text-muted-foreground max-[900px]:hidden'>{t`Still here: returned that day or later`}</span>
      </TabBar>
      {shown === 'weeks' && <WeekTable weeks={retention.weeks} />}
      {shown === 'novels' && <GroupTable label={t`First novel`} groups={retention.firstNovels} nameOf={nameNovel} />}
      {shown === 'sources' && <GroupTable label={t`First source`} groups={retention.firstSources} nameOf={nameSource} />}
      {shown === 'languages' && <GroupTable label={t`Language`} groups={retention.languages} nameOf={formatLanguage} />}
    </>
  )
}
