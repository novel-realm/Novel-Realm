import { t } from '@lingui/core/macro'
import { useState } from 'react'
import { FormDialog } from '@/components/form-dialog/ui/form-dialog'
import { FIELD_CLASSES, FormField } from '@/components/form-field/ui/form-field'
import { ApiError } from '@/lib/api/api.error'
import { useRenameMember } from '../hooks/member-decisions.mutations'

const LONGEST_PSEUDO = 30

function reasonOf(error: Error | null): string | undefined {
  if (error instanceof ApiError) return error.fieldErrors.pseudo ?? error.message

  return error?.message
}

/** Asks for the pseudo to give a member. */
export function RenameDialog({ memberId, pseudo, onClose }: Readonly<{ memberId: number; pseudo: string; onClose: () => void }>) {
  const [name, setName] = useState(pseudo)
  const rename = useRenameMember(memberId)

  const submit = () => {
    const wanted = name.trim()

    if (wanted === pseudo) {
      onClose()

      return
    }

    rename.mutate(wanted, { onSuccess: onClose })
  }

  return (
    <FormDialog
      title={t`Rename ${pseudo}`}
      description={t`The new username replaces the old one everywhere, including in their messages.`}
      submitLabel={t`Rename`}
      isPending={rename.isPending}
      error={reasonOf(rename.error)}
      onSubmit={submit}
      onClose={onClose}
    >
      <FormField label={t`Username`}>
        <input
          required
          maxLength={LONGEST_PSEUDO}
          autoComplete='off'
          value={name}
          onChange={(event) => {
            setName(event.target.value)
          }}
          className={FIELD_CLASSES}
        />
      </FormField>
    </FormDialog>
  )
}
