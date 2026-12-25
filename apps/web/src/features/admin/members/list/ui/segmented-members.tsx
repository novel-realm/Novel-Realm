import { t } from '@lingui/core/macro'
import { useState } from 'react'
import { SearchField } from '@/components/search-field/ui/search-field'
import { TabBar } from '@/components/tab-bar/ui/tab-bar'
import type { Member } from '../../table/types/member.types'
import { MemberTable } from '../../table/ui/member-table'
import { useSegment } from '../hooks/use-segment'
import { membersOf, segmentTabs } from '../lib/segments.helpers'

/** The members by segment and by pseudo. */
export function SegmentedMembers({ members }: Readonly<{ members: readonly Member[] }>) {
  const [asked, setSegment] = useSegment()
  const [words, setWords] = useState('')
  const tabs = segmentTabs(members)
  // The segment of the suspended goes away with the last of them.
  const segment = tabs.find(({ id }) => id === asked)?.id ?? 'all'

  return (
    <>
      <TabBar label={t`Members to see`} tabs={tabs} value={segment} onChange={setSegment}>
        <SearchField label={t`Search username`} value={words} onChange={setWords} />
      </TabBar>
      <MemberTable key={segment} members={membersOf(members, segment, words)} />
    </>
  )
}
