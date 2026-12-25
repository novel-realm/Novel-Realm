import { t } from '@lingui/core/macro'
import { useState } from 'react'
import { FormDialog } from '@/components/form-dialog/ui/form-dialog'
import {
  formatNotice,
  NoticeField,
  REASON_LABELS,
  SUSPENSION_LABELS,
  type ReportReason,
  type SuspensionLength,
} from '@/features/admin/actions'
import { useSuspendMember } from '../hooks/member-decisions.mutations'
import { ChoiceField } from './choice-field'

interface SuspensionDialogProps {
  memberId: number
  pseudo: string
  onClose: () => void
}

/** Asks how long and why a member may not write any more, and what they are told. */
export function SuspensionDialog({ memberId, pseudo, onClose }: Readonly<SuspensionDialogProps>) {
  const [length, setLength] = useState<SuspensionLength>('SEVEN_DAYS')
  const [reason, setReason] = useState<ReportReason>('SPOILER')
  // Another length or reason writes the mail again: the former words would tell the member something false.
  const [ownWords, setOwnWords] = useState<string | null>(null)
  const suspend = useSuspendMember(memberId)

  const notice = ownWords ?? formatNotice('Your account is suspended.', { reason, suspension: length })

  return (
    <FormDialog
      title={t`Suspend ${pseudo}`}
      description={t`This account can still read, but cannot post.`}
      submitLabel={t`Suspend`}
      isPending={suspend.isPending}
      error={suspend.error?.message}
      onSubmit={() => {
        suspend.mutate({ length, reason, notice }, { onSuccess: onClose })
      }}
      onClose={onClose}
    >
      <ChoiceField
        label={t`Length`}
        labels={SUSPENSION_LABELS}
        value={length}
        onChange={(next) => {
          setLength(next)
          setOwnWords(null)
        }}
      />
      <ChoiceField
        label={t`Reason`}
        labels={REASON_LABELS}
        value={reason}
        onChange={(next) => {
          setReason(next)
          setOwnWords(null)
        }}
      />
      <NoticeField pseudo={pseudo} notice={notice} onChange={setOwnWords} />
    </FormDialog>
  )
}
