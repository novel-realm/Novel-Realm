import { t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { SearchField } from '@/components/search-field/ui/search-field'
import { SelectMenu } from '@/components/select-menu/ui/select-menu'
import { TabBar } from '@/components/tab-bar/ui/tab-bar'
import { AdminPage, PageRegion } from '@/features/admin/frame'
import { GroupFilter, PeriodFilter, useScope } from '@/features/admin/scope'
import { formatSource } from '@/lib/format/sources.formatters'
import { NovelTable } from '../../table/ui/novel-table'
import { novelsQuery, sourceChoicesQuery } from '../hooks/novels.queries'
import { novelsOf, segmentTabs, type NovelSegment } from '../lib/segments.helpers'

const EVERY_SOURCE = ''

/** The novels read in the period, by source, by how their readers change, and by the words typed. */
export function NovelsScreen() {
  const { days, group } = useScope()
  const [source, setSource] = useState(EVERY_SOURCE)
  const [segment, setSegment] = useState<NovelSegment>('all')
  const [words, setWords] = useState('')

  const read = useQuery(novelsQuery({ days, group }, source === EVERY_SOURCE ? null : source))
  const choices = useQuery(sourceChoicesQuery({ days, group }))

  return (
    <AdminPage
      title={t`Novels`}
      controls={
        <>
          <SelectMenu
            label={t`Source`}
            value={source}
            options={[
              { id: EVERY_SOURCE, label: t`All sources` },
              ...(choices.data?.sources ?? []).map(({ source: key }) => ({ id: key, label: formatSource(key) })),
            ]}
            onChange={setSource}
          />
          <GroupFilter />
          <PeriodFilter />
        </>
      }
    >
      <PageRegion read={read}>
        {({ novels, readers }) => (
          <>
            <TabBar label={t`Novels to show`} tabs={segmentTabs(novels)} value={segment} onChange={setSegment}>
              <SearchField label={t`Search a title or an author`} value={words} onChange={setWords} />
            </TabBar>
            <NovelTable key={segment} novels={novelsOf(novels, segment, words)} readers={readers} />
          </>
        )}
      </PageRegion>
    </AdminPage>
  )
}
