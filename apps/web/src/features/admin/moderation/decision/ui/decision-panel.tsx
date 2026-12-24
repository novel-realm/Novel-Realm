import { i18n } from '@lingui/core'
import { t } from '@lingui/core/macro'
import { Button } from '@/components/primitives/button'
import { ACTION_LABELS } from '@/features/admin/actions'
import type { ModerationCaseDetailResponse, ModerationDecisionRequest } from '@/lib/api/schema'
import { useKeyShortcuts } from '../../keyboard/hooks/use-key-shortcuts'
import { dismissalOf, movesOf } from '../lib/choice.helpers'
import { DecisionForm } from './decision-form'
import { MemberFacts } from './member-facts'

interface DecisionPanelProps {
  open: ModerationCaseDetailResponse
  isPending: boolean
  onDecide: (decision: ModerationDecisionRequest) => void
}

/** The author of what was reported, and the decision about it. */
export function DecisionPanel({ open, isPending, onDecide }: Readonly<DecisionPanelProps>) {
  const [advised] = movesOf(open)

  const dismiss = () => {
    onDecide(dismissalOf(open))
  }

  useKeyShortcuts({ r: dismiss })

  return (
    <>
      <MemberFacts member={open.member} />
      {advised !== undefined && <DecisionForm open={open} advised={advised} isPending={isPending} onDecide={onDecide} />}
      <Button
        variant='outline'
        disabled={isPending}
        onClick={dismiss}
        className='mt-2.5 h-[35px] w-full bg-background text-[length:inherit] font-medium max-[680px]:h-[42px]'
      >
        {i18n.t(ACTION_LABELS.DISMISSED)}
      </Button>
      <p className='mt-3 text-muted-foreground max-[680px]:hidden'>{t`Keyboard: M applies, R dismisses, J and K change cases.`}</p>
    </>
  )
}
