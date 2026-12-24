import { useQuery } from '@tanstack/react-query'
import { PageRegion } from '@/features/admin/frame'
import { MemberTable } from '@/features/admin/members'
import { NovelTable } from '@/features/admin/novels'
import { useScope } from '@/features/admin/scope'
import { sourceNovelsQuery, sourceReadersQuery } from '../hooks/sources.queries'

interface SourceListProps {
  source: string
}

export function SourceNovels({ source }: Readonly<SourceListProps>) {
  const { days, group } = useScope()
  const read = useQuery(sourceNovelsQuery({ days, group }, source))

  return <PageRegion read={read}>{({ novels, readers }) => <NovelTable novels={novels} readers={readers} />}</PageRegion>
}

export function SourceReaders({ source }: Readonly<SourceListProps>) {
  const { days, group } = useScope()
  const read = useQuery(sourceReadersQuery({ days, group }, source))

  return <PageRegion read={read}>{({ members }) => <MemberTable members={members} />}</PageRegion>
}
