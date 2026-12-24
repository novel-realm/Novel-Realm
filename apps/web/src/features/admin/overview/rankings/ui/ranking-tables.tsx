import { useQuery } from '@tanstack/react-query'
import { PageRegion } from '@/features/admin/frame'
import { MemberTable } from '@/features/admin/members'
import { ChapterTable, NovelTable } from '@/features/admin/novels'
import { useScope } from '@/features/admin/scope'
import { SourceTable } from '@/features/admin/sources'
import { chapterRankingQuery, memberRankingQuery, novelRankingQuery, sourceRankingQuery } from '../hooks/rankings.queries'

export function NovelRanking() {
  const { days, group } = useScope()

  return (
    <PageRegion read={useQuery(novelRankingQuery({ days, group }))}>
      {({ novels, readers }) => <NovelTable novels={novels} readers={readers} isExcerpt />}
    </PageRegion>
  )
}

export function SourceRanking() {
  const { days, group } = useScope()

  return (
    <PageRegion read={useQuery(sourceRankingQuery({ days, group }))}>
      {({ sources, readers }) => <SourceTable sources={sources} readers={readers} />}
    </PageRegion>
  )
}

export function ChapterRanking() {
  const { days, group } = useScope()

  return (
    <PageRegion read={useQuery(chapterRankingQuery({ days, group }))}>
      {({ chapters }) => <ChapterTable chapters={chapters} isExcerpt />}
    </PageRegion>
  )
}

export function MemberRanking() {
  const { days, group } = useScope()

  return (
    <PageRegion read={useQuery(memberRankingQuery({ days, group }))}>
      {({ members }) => <MemberTable members={members} isExcerpt />}
    </PageRegion>
  )
}
