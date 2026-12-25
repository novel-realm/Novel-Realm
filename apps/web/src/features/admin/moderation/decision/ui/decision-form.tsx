import { i18n } from '@lingui/core'
import { t } from '@lingui/core/macro'
import { useRef, useState } from 'react'
import { FIELD_CLASSES, FormField } from '@/components/form-field/ui/form-field'
import { Button } from '@/components/primitives/button'
import { NoticeField } from '@/features/admin/actions'
import type { ModerationCaseDetailResponse, ModerationDecisionRequest } from '@/lib/api/schema'
import { formatCount } from '@/lib/format/numbers.formatters'
import { useKeyShortcuts } from '../../keyboard/hooks/use-key-shortcuts'
import { MOVE_LABELS } from '../constants/move-labels.constants'
import { advisedChoice, decisionOf, moveFor, movesOf } from '../lib/choice.helpers'
import { reasonOptions, suspensionOptions } from '../lib/decision-options.helpers'
import { formatDecision, formatDecisionNotice } from '../lib/decision-words.formatters'
import type { Choice, Move } from '../types/choice.types'
import { ChoiceSelect } from './choice-select'

interface DecisionFormProps {
  open: ModerationCaseDetailResponse
  advised: Move
  isPending: boolean
  onDecide: (decision: ModerationDecisionRequest) => void
}

/** What to do about the message, how long to suspend its author, and what they are told. */
export function DecisionForm({ open, advised, isPending, onDecide }: Readonly<DecisionFormProps>) {
  const form = useRef<HTMLFormElement>(null)
  const [choice, setChoice] = useState<Choice>(() => advisedChoice(open, advised))
  const [ownWords, setOwnWords] = useState<string | null>(null)

  const moves = movesOf(open)
  const chapters = formatCount(open.chapters)
  const message = ownWords ?? formatDecisionNotice(choice)

  // Another choice writes the message again: the words of the former one would tell the author something false.
  const change = (part: Partial<Choice>) => {
    setChoice({ ...choice, ...part })
    setOwnWords(null)
  }

  useKeyShortcuts({
    m: () => {
      form.current?.requestSubmit()
    },
  })

  return (
    <form
      ref={form}
      onSubmit={(event) => {
        event.preventDefault()
        onDecide(decisionOf(choice, message))
      }}
    >
      <ChoiceSelect
        label={t`Reason`}
        value={choice.reason}
        options={reasonOptions()}
        onChange={(reason) => {
          change({ reason, move: moveFor(reason, moves, choice.move) })
        }}
      />
      {moves.length > 1 && (
        <ChoiceSelect
          label={t`Decision`}
          value={choice.move}
          options={moves.map((id) => ({ id, label: i18n.t(MOVE_LABELS[id]) }))}
          onChange={(move) => {
            change({ move })
          }}
        />
      )}
      {choice.move === 'HIDE_UNTIL_CHAPTER' && (
        <FormField label={t`Chapter to have read, of ${chapters}`}>
          <input
            type='number'
            required
            min={1}
            max={open.chapters}
            value={choice.chapter}
            onChange={(event) => {
              change({ chapter: event.target.value })
            }}
            className={FIELD_CLASSES}
          />
        </FormField>
      )}
      <ChoiceSelect
        label={t`Suspension`}
        value={choice.suspension}
        options={suspensionOptions()}
        onChange={(suspension) => {
          change({ suspension })
        }}
      />
      <NoticeField pseudo={open.member.pseudo} notice={message} onChange={setOwnWords} />
      <Button
        type='submit'
        disabled={isPending}
        className='mt-[18px] h-auto min-h-[35px] w-full py-1.5 text-[length:inherit] font-medium whitespace-normal max-[680px]:min-h-[42px]'
      >
        {formatDecision(choice)}
      </Button>
    </form>
  )
}
