import { i18n } from '@lingui/core'
import { msg, t } from '@lingui/core/macro'
import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { FormDialog } from '@/components/form-dialog/ui/form-dialog'
import { useResetPassword } from '../hooks/member-decisions.mutations'

const TITLE = msg`Temporary password`

/** The password that was just made. This page is the only place that ever holds it. */
function ShownPassword({ pseudo, password, onClose }: Readonly<{ pseudo: string; password: string; onClose: () => void }>) {
  const copy = useMutation({ mutationFn: () => navigator.clipboard.writeText(password) })

  return (
    <FormDialog
      title={i18n.t(TITLE)}
      description={t`Give it to ${pseudo} now: it will no longer be shown.`}
      submitLabel={copy.isSuccess ? t`Copied` : t`Copy`}
      closeLabel={t`Close`}
      isPending={copy.isPending}
      error={copy.isError ? t`Copying failed: select it to copy it.` : undefined}
      onSubmit={() => {
        copy.mutate()
      }}
      onClose={onClose}
    >
      <output className='mt-3.5 block rounded-md border bg-muted px-3 py-2.5 font-mono text-base break-all select-all'>{password}</output>
    </FormDialog>
  )
}

/** Replaces the password of a member who lost theirs, and shows the new one once. */
export function PasswordDialog({ memberId, pseudo, onClose }: Readonly<{ memberId: number; pseudo: string; onClose: () => void }>) {
  const [password, setPassword] = useState<string | null>(null)
  const reset = useResetPassword(memberId, setPassword)

  if (password !== null) return <ShownPassword pseudo={pseudo} password={password} onClose={onClose} />

  return (
    <FormDialog
      title={i18n.t(TITLE)}
      description={t`You will see it once and give it to ${pseudo}. Their devices will be signed out. First, make sure the request really came from them.`}
      submitLabel={t`Create`}
      isPending={reset.isPending}
      error={reset.error?.message}
      onSubmit={() => {
        reset.mutate()
      }}
      onClose={onClose}
    />
  )
}
