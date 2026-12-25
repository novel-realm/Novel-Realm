import { t } from '@lingui/core/macro'
import { useState } from 'react'
import { Button } from '@/components/primitives/button'
import { cn } from '@/lib/styling/class-names'
import type { MemberDetail } from '../../detail/types/member-detail.types'
import { useLiftSuspension } from '../hooks/member-decisions.mutations'
import { PasswordDialog } from './password-dialog'
import { RenameDialog } from './rename-dialog'
import { SuspensionDialog } from './suspension-dialog'

const BUTTON =
  'h-[31px] bg-background px-[11px] text-[13.5px] font-medium hover:border-muted-foreground hover:bg-background max-[680px]:h-10 dark:bg-background dark:hover:bg-background'

type Question = 'pseudo' | 'password' | 'suspension'

/** What an administrator can do about an account. The API refuses the ones of the other administrators, and says so. */
export function MemberActions({ detail }: Readonly<{ detail: MemberDetail }>) {
  const { id, pseudo } = detail.member
  const [question, setQuestion] = useState<Question | null>(null)
  const lift = useLiftSuspension(id)

  const close = () => {
    setQuestion(null)
  }

  return (
    <>
      <Button
        variant='outline'
        className={BUTTON}
        onClick={() => {
          setQuestion('pseudo')
        }}
      >
        {t`Rename`}
      </Button>
      {detail.passwordAccount && (
        <Button
          variant='outline'
          className={BUTTON}
          onClick={() => {
            setQuestion('password')
          }}
        >
          {t`Password`}
        </Button>
      )}
      {detail.suspension === null ? (
        <Button
          variant='outline'
          className={cn(BUTTON, 'text-destructive hover:text-destructive')}
          onClick={() => {
            setQuestion('suspension')
          }}
        >
          {t`Suspend`}
        </Button>
      ) : (
        <Button
          variant='outline'
          className={BUTTON}
          disabled={lift.isPending}
          onClick={() => {
            lift.mutate(undefined)
          }}
        >
          {t`Lift suspension`}
        </Button>
      )}
      {question === 'pseudo' && <RenameDialog memberId={id} pseudo={pseudo} onClose={close} />}
      {question === 'password' && <PasswordDialog memberId={id} pseudo={pseudo} onClose={close} />}
      {question === 'suspension' && <SuspensionDialog memberId={id} pseudo={pseudo} onClose={close} />}
    </>
  )
}
