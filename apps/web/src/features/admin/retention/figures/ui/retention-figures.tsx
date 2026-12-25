import { plural, t } from '@lingui/core/macro'
import { FigureStrip, type Figure } from '@/components/figure-strip/ui/figure-strip'
import type { ApiResponse } from '@/lib/api/api.call'
import { formatShare } from '@/lib/format/numbers.formatters'

type Retention = ApiResponse<'/api/admin/insight/retention', 'get'>

function markFigure({ day, share, members }: Retention['marks'][number]): Figure {
  return {
    id: `day-${String(day)}`,
    label: t`Still here after ${plural(day, { one: '# day', other: '# days' })}`,
    value: share === null ? '—' : formatShare(share),
    note: share === null ? t`Too early to know` : t`of ${plural(members, { one: '# sign-up', other: '# sign-ups' })}`,
  }
}

export function RetentionFigures({ retention }: Readonly<{ retention: Retention }>) {
  const { marks, unopened, firstSteps, period } = retention
  const { joined } = firstSteps
  const { days } = period

  return (
    <FigureStrip
      figures={[
        ...marks.map(markFigure),
        {
          id: 'unopened',
          label: t`Opened nothing`,
          value: joined === 0 ? '—' : formatShare(unopened / joined),
          note: t`of ${plural(joined, { one: '# sign-up', other: '# sign-ups' })}, last ${days} days`,
        },
      ]}
    />
  )
}
