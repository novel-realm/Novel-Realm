import { t } from '@lingui/core/macro'
import { DataTable } from '@/components/data-table/ui/data-table'
import { Meter } from '@/components/meter/ui/meter'
import { Blank, QuietCount } from '@/features/admin/frame'
import type { ReadingStepResponse } from '@/lib/api/schema'
import { formatCount, formatShare, shareOf } from '@/lib/format/numbers.formatters'

interface StepTableProps {
  steps: readonly ReadingStepResponse[]
  /** Every member who opened the novel, against whom the share of a step is told. */
  opened: number
}

/** How far the readers of a novel are, and how many stopped there. */
export function StepTable({ steps, opened }: Readonly<StepTableProps>) {
  return (
    <DataTable
      label={t`Where they are`}
      rows={steps}
      rowKey={(step) => step.fromChapter}
      empty={t`Nobody has opened it yet.`}
      columns={[
        {
          id: 'chapters',
          label: t`Chapters`,
          cell: (step) => {
            const from = formatCount(step.fromChapter)
            const to = formatCount(step.toChapter)

            return <b className='font-semibold'>{t`${from} to ${to}`}</b>
          },
          sortBy: (step) => step.fromChapter,
        },
        {
          id: 'members',
          label: t`Readers`,
          align: 'end',
          cell: (step) => <b className='font-semibold'>{formatCount(step.members)}</b>,
          sortBy: (step) => step.members,
        },
        { id: 'meter', label: '', width: '32%', from: 'phone', cell: (step) => <Meter share={shareOf(step.members, opened)} /> },
        { id: 'share', label: t`Share`, align: 'end', cell: (step) => (opened === 0 ? <Blank /> : formatShare(step.members / opened)) },
        {
          id: 'stillReading',
          label: t`Still reading`,
          align: 'end',
          from: 'phone',
          cell: (step) => <QuietCount value={step.stillReading} />,
          sortBy: (step) => step.stillReading,
        },
        {
          id: 'stopped',
          label: t`Stopped`,
          align: 'end',
          cell: (step) => <QuietCount value={step.stopped} />,
          sortBy: (step) => step.stopped,
        },
        {
          id: 'stoppedShare',
          label: t`Share stopped`,
          align: 'end',
          from: 'phone',
          cell: (step) => (step.members === 0 ? <Blank /> : formatShare(step.stopped / step.members)),
          sortBy: (step) => (step.members === 0 ? null : step.stopped / step.members),
        },
      ]}
    />
  )
}
