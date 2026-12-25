import { i18n } from '@lingui/core'
import { msg, t } from '@lingui/core/macro'
import { DataTable } from '@/components/data-table/ui/data-table'
import { Meter } from '@/components/meter/ui/meter'
import type { ApiResponse } from '@/lib/api/api.call'
import { formatCount, formatShare } from '@/lib/format/numbers.formatters'

const STEPS = [
  { id: 'joined', label: msg`Account created` },
  { id: 'opened', label: msg`Chapter opened` },
  { id: 'finished', label: msg`Chapter finished` },
  { id: 'readTwoDays', label: msg`Read on 2 days` },
  { id: 'keptNovel', label: msg`Novel kept` },
] as const

interface FirstStepsTableProps {
  steps: ApiResponse<'/api/admin/insight/overview', 'get'>['firstSteps']
}

/** How far the members who joined in the period went, each step beside all of them. */
export function FirstStepsTable({ steps }: Readonly<FirstStepsTableProps>) {
  return (
    <DataTable
      label={t`New members’ first steps`}
      isPlain
      rows={steps.joined === 0 ? [] : STEPS}
      rowKey={(step) => step.id}
      columns={[
        { id: 'step', label: t`Step`, cell: (step) => i18n.t(step.label) },
        { id: 'meter', label: '', width: '28%', cell: (step) => <Meter share={steps[step.id] / steps.joined} /> },
        {
          id: 'members',
          label: t`Members`,
          align: 'end',
          cell: (step) => <span className='font-semibold'>{formatCount(steps[step.id])}</span>,
        },
        { id: 'share', label: t`Share`, align: 'end', cell: (step) => formatShare(steps[step.id] / steps.joined) },
      ]}
      empty={t`No one in this period.`}
    />
  )
}
