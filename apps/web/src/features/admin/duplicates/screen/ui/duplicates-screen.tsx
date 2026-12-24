import { useQuery } from '@tanstack/react-query'
import { t } from '@lingui/core/macro'
import { useState } from 'react'
import { FigureStrip } from '@/components/figure-strip/ui/figure-strip'
import { SectionHeading } from '@/components/section-heading/ui/section-heading'
import { AdminPage, PageRegion } from '@/features/admin/frame'
import type { DuplicatedNovelResponse } from '@/lib/api/schema'
import { formatCount } from '@/lib/format/numbers.formatters'
import { duplicatesQuery } from '../../merge/hooks/duplicates.queries'
import { MergeDialog } from '../../merge/ui/merge-dialog'
import { duplicateTotals } from '../lib/duplicates.helpers'
import { DuplicateTable } from './duplicate-table'

function DuplicateFigures({ novels }: Readonly<{ novels: readonly DuplicatedNovelResponse[] }>) {
  const totals = duplicateTotals(novels)

  return (
    <FigureStrip
      figures={[
        { id: 'novels', label: t`Duplicated novels`, value: formatCount(totals.novels), note: t`Same title on several sources` },
        { id: 'sheets', label: t`Extra entries`, value: formatCount(totals.extraSheets), note: t`One entry per source` },
        {
          id: 'readers',
          label: t`Readers set apart`,
          value: formatCount(totals.readersApart),
          note: t`Their source does not show the discussion`,
        },
        {
          id: 'written',
          label: t`Comments and reviews concerned`,
          value: formatCount(totals.written),
          note: t`Brought together on one entry`,
        },
      ]}
    />
  )
}

/** The novels the catalogue holds as several sheets, and the way to make one of them. */
export function DuplicatesScreen() {
  const read = useQuery(duplicatesQuery)
  const [asked, setAsked] = useState<DuplicatedNovelResponse | null>(null)

  return (
    <AdminPage title={t`Duplicates`}>
      <PageRegion read={read}>
        {({ novels }) => (
          <>
            <DuplicateFigures novels={novels} />
            <SectionHeading title={t`To merge`}>
              <span className='text-muted-foreground max-[680px]:hidden'>{t`The entry with the most comments is kept`}</span>
            </SectionHeading>
            <DuplicateTable novels={novels} onMerge={setAsked} />
          </>
        )}
      </PageRegion>
      {asked !== null && (
        <MergeDialog
          novel={asked}
          onClose={() => {
            setAsked(null)
          }}
        />
      )}
    </AdminPage>
  )
}
