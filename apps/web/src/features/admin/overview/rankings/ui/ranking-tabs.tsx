import { i18n } from '@lingui/core'
import { t } from '@lingui/core/macro'
import { useState } from 'react'
import { TabBar } from '@/components/tab-bar/ui/tab-bar'
import { TextLink } from '@/components/text-link/ui/text-link'
import { RANKINGS } from '../constants/rankings.constants'
import { LanguageTable, type LanguageTableProps } from './language-table'
import { ChapterRanking, MemberRanking, NovelRanking, SourceRanking } from './ranking-tables'

type RankingId = (typeof RANKINGS)[number]['id']

/** The first rows of the tables other pages hold whole, one at a time: a table is read once its tab shows. */
export function RankingTabs({ languages }: Readonly<LanguageTableProps>) {
  const [shown, setShown] = useState<RankingId>('novels')
  const ranking = RANKINGS.find(({ id }) => id === shown)
  const more = ranking?.more ?? null

  return (
    <>
      <TabBar label={t`Rankings`} tabs={RANKINGS.map(({ id, label }) => ({ id, label: i18n.t(label) }))} value={shown} onChange={setShown}>
        {more === null ? undefined : <TextLink to={more.to}>{i18n.t(more.label)}</TextLink>}
      </TabBar>
      {shown === 'novels' && <NovelRanking />}
      {shown === 'sources' && <SourceRanking />}
      {shown === 'chapters' && <ChapterRanking />}
      {shown === 'members' && <MemberRanking />}
      {shown === 'languages' && <LanguageTable languages={languages} />}
    </>
  )
}
