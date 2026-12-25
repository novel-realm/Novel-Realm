import { i18n } from '@lingui/core'
import { t } from '@lingui/core/macro'
import type { Column } from '@/components/data-table/types/data-table.types'
import { CellLink } from '@/components/data-table/ui/cell-link'
import { DataTable } from '@/components/data-table/ui/data-table'
import { ActionMail, formatAction, REASON_LABELS, useUndoAction, type ModerationAction } from '@/features/admin/actions'
import { Blank } from '@/features/admin/frame'
import { paths } from '@/lib/routing/paths.constants'
import { formatDoneAt } from '../lib/done-at.formatters'

/** The pseudo the API gives a closed account, whose page is gone. */
const CLOSED_ACCOUNT = 'Deleted account'

function ActionMember({ action }: Readonly<{ action: ModerationAction }>) {
  if (action.pseudo === CLOSED_ACCOUNT) return <span className='text-muted-foreground'>{t`Deleted account`}</span>

  return <CellLink to={paths.admin.member(action.memberId)}>{action.pseudo}</CellLink>
}

const columns = (): readonly Column<ModerationAction>[] => [
  {
    id: 'when',
    label: t`When`,
    from: 'phone',
    cell: (action) => <span className='text-muted-foreground'>{formatDoneAt(action.doneAt)}</span>,
  },
  {
    id: 'member',
    label: t`Member`,
    width: '20%',
    cut: true,
    cell: (action) => <ActionMember action={action} />,
  },
  {
    id: 'action',
    label: t({ message: 'Action', context: 'log' }),
    cell: (action) => (
      <>
        <span className='whitespace-normal'>{formatAction(action)}</span>
        <span className='block text-muted-foreground min-[681px]:hidden'>{formatDoneAt(action.doneAt)}</span>
      </>
    ),
  },
  {
    id: 'reason',
    label: t`Reason`,
    from: 'phone',
    cell: (action) => (action.reason === null ? <Blank /> : i18n.t(REASON_LABELS[action.reason])),
  },
  { id: 'mail', label: t`Mail`, cell: (action) => <ActionMail action={action} /> },
  { id: 'admin', label: t`By`, from: 'phone', cell: (action) => action.admin ?? <Blank /> },
]

/** What the team did, a line each, with the way to take back what can be. */
export function LogTable({ actions }: Readonly<{ actions: readonly ModerationAction[] }>) {
  const undo = useUndoAction()

  const undoColumn: Column<ModerationAction> = {
    id: 'undo',
    label: '',
    align: 'end',
    width: '72px',
    cell: (action) => {
      if (action.undoneAt !== null) return <span className='text-muted-foreground'>{t`Undone`}</span>

      const { pseudo } = action
      const done = formatAction(action)

      return (
        action.undoable && (
          <button
            type='button'
            aria-label={t`Undo for ${pseudo}: ${done}`}
            disabled={undo.isPending}
            onClick={() => {
              undo.mutate(action.id)
            }}
            className='text-muted-foreground opacity-0 group-hover:opacity-100 hover:text-foreground focus-visible:opacity-100 [@media(hover:none)]:opacity-100'
          >
            {t`Undo`}
          </button>
        )
      )
    },
  }

  return (
    <DataTable
      label={t`Moderation log`}
      columns={[...columns(), undoColumn]}
      rows={actions}
      rowKey={(action) => action.id}
      pageSize={actions.length}
      empty={t`The team has not done anything yet. Every decision will appear here.`}
    />
  )
}
