import { plural, t } from '@lingui/core/macro'
import { useState } from 'react'
import { TabBar } from '@/components/tab-bar/ui/tab-bar'
import { MetricChart, MetricStrip, type MetricItem } from '@/features/admin/metrics'
import type { SourceInsightListResponse } from '@/lib/api/schema'
import { formatSource } from '@/lib/format/sources.formatters'
import { SourceTable } from '../../table/ui/source-table'
import { SourceNovels, SourceReaders } from './source-lists'

const CHART_HEIGHT = 220
/** One line of the strip. The other sources stay in the table. */
const COMPARED = 6

type SourceList = 'all' | 'novels' | 'readers'

const formatReaders = (readers: number) => plural(readers, { one: '# reader', other: '# readers' })

interface SourceComparisonProps {
  answer: SourceInsightListResponse
  /** The source the address names, whose novels open at once. */
  asked: string | undefined
}

/** The readers of each source, and what they read on the one that is chosen. */
export function SourceComparison({ answer, asked }: Readonly<SourceComparisonProps>) {
  const [chosen, setChosen] = useState(asked)
  const [list, setList] = useState<SourceList>(asked === undefined ? 'all' : 'novels')
  const { sources, readers, period } = answer
  const current = sources.find(({ source }) => source === chosen) ?? sources[0]

  if (current === undefined) return <p className='py-[34px] text-muted-foreground'>{t`No source.`}</p>

  const name = formatSource(current.source)

  const items = sources.map(({ source, readers: metric }): MetricItem => {
    const label = formatSource(source)

    return { id: source, label, legend: t`Readers per day on ${label}`, unit: 'count', metric }
  })

  const drawn = items.find(({ id }) => id === current.source)

  return (
    <>
      <MetricStrip items={items.slice(0, COMPARED)} selected={current.source} onSelect={setChosen} formatTotal={formatReaders} />
      {drawn !== undefined && <MetricChart item={drawn} period={period} height={CHART_HEIGHT} />}
      <div className='mt-3.5'>
        <TabBar<SourceList>
          label={t`Sources, novels and readers`}
          tabs={[
            { id: 'all', label: t`All sources`, count: sources.length },
            { id: 'novels', label: t`Novels read on ${name}`, count: current.novelsRead },
            { id: 'readers', label: t`Readers of ${name}`, count: current.readers.total },
          ]}
          value={list}
          onChange={setList}
        />
        {list === 'all' && <SourceTable sources={sources} readers={readers} />}
        {list === 'novels' && <SourceNovels source={current.source} />}
        {list === 'readers' && <SourceReaders source={current.source} />}
      </div>
    </>
  )
}
