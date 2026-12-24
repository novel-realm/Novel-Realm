import { i18n } from '@lingui/core'
import { msg, t } from '@lingui/core/macro'
import { DataTable } from '@/components/data-table/ui/data-table'
import { SectionHeading } from '@/components/section-heading/ui/section-heading'
import type { ApiResponse } from '@/lib/api/api.call'
import { formatCount } from '@/lib/format/numbers.formatters'
import { paths } from '@/lib/routing/paths.constants'

const LINES = [
  { id: 'reports', label: msg`Reports to review`, to: paths.admin.moderation, state: null, tone: 'text-destructive' },
  { id: 'duplicatedNovels', label: msg`Duplicate novels`, to: paths.admin.duplicates, state: null, tone: 'text-warning' },
  {
    id: 'unopenedMembers',
    label: msg`New members who opened nothing`,
    to: paths.admin.members,
    state: { segment: 'unread' },
    tone: 'text-foreground',
  },
] as const

interface TodoListProps {
  todo: ApiResponse<'/api/admin/insight/overview', 'get'>['todo']
}

/** What waits for the team, each line leading to the page where it is dealt with. */
export function TodoList({ todo }: Readonly<TodoListProps>) {
  return (
    <>
      <SectionHeading title={t`To do`} />
      <DataTable
        label={t`To do`}
        isPlain
        hasHead={false}
        rows={LINES.filter(({ id }) => todo[id] > 0)}
        rowKey={(line) => line.id}
        rowHref={(line) => line.to}
        rowState={(line) => line.state}
        columns={[
          { id: 'subject', label: t`Subject`, cell: (line) => <span className='font-normal'>{i18n.t(line.label)}</span> },
          {
            id: 'count',
            label: t`Count`,
            align: 'end',
            cell: (line) => <span className={`font-semibold ${line.tone}`}>{formatCount(todo[line.id])}</span>,
          },
        ]}
        empty={t`Nothing to do.`}
      />
    </>
  )
}
