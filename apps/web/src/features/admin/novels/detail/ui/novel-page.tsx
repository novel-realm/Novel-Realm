import { t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import { AdminPage, PageRegion } from '@/features/admin/frame'
import { MetricBoard } from '@/features/admin/metrics'
import { GroupFilter, PeriodFilter, useScope } from '@/features/admin/scope'
import { ApiError } from '@/lib/api/api.error'
import { paths } from '@/lib/routing/paths.constants'
import { novelQuery } from '../hooks/novel.queries'
import { novelMetrics } from '../lib/novel-metrics.mappers'
import { MissingNovel } from './missing-novel'
import { NovelFacts } from './novel-facts'
import { NovelSections } from './novel-sections'

const NOT_FOUND = 404
const CHART_HEIGHT = 220

/** What is known of a novel, its figures of the period, and who reads it. */
export function NovelPage({ id }: Readonly<{ id: number }>) {
  const { days, group } = useScope()
  const read = useQuery(novelQuery(id, { days, group }))

  if (read.error instanceof ApiError && read.error.status === NOT_FOUND) return <MissingNovel />

  return (
    <AdminPage
      title={read.data?.title ?? t`Novel`}
      parent={{ label: t`Novels`, to: paths.admin.novels }}
      controls={
        <>
          <GroupFilter />
          <PeriodFilter />
        </>
      }
    >
      <PageRegion read={read}>
        {(novel) => (
          <>
            <NovelFacts novel={novel} />
            <MetricBoard items={novelMetrics(novel.metrics)} period={novel.period} height={CHART_HEIGHT} />
            <NovelSections novel={novel} />
          </>
        )}
      </PageRegion>
    </AdminPage>
  )
}
