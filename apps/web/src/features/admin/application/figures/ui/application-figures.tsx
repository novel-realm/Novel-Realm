import { plural, t } from '@lingui/core/macro'
import { FigureStrip } from '@/components/figure-strip/ui/figure-strip'
import type { ApiResponse } from '@/lib/api/api.call'
import { formatCount } from '@/lib/format/numbers.formatters'

interface ApplicationFiguresProps {
  application: ApiResponse<'/api/admin/insight/application', 'get'>
}

export function ApplicationFigures({ application }: Readonly<ApplicationFiguresProps>) {
  const { latestVersion, minimumVersion, phones, upToDate, notificationsEnabled } = application
  const amongPhones = t`of ${plural(phones, { one: '# known phone', other: '# known phones' })}`

  return (
    <FigureStrip
      figures={[
        {
          id: 'latest',
          label: t`Latest version`,
          value: latestVersion ?? '—',
          note: latestVersion === null ? t`None on this server` : t`The one the server offers`,
        },
        { id: 'upToDate', label: t`Up to date`, value: latestVersion === null ? '—' : formatCount(upToDate), note: amongPhones },
        {
          id: 'minimum',
          label: t`Minimum version`,
          value: minimumVersion ?? '—',
          note: minimumVersion === null ? t`None is blocked` : t`The oldest are blocked`,
        },
        { id: 'notifications', label: t`Notifications on`, value: formatCount(notificationsEnabled), note: amongPhones },
      ]}
    />
  )
}
