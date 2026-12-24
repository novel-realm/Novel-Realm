import { t } from '@lingui/core/macro'
import type { ReactNode } from 'react'
import { Button } from '@/components/primitives/button'
import { DialogFrame } from './dialog-frame'

interface FormDialogProps {
  title: string
  /** What will happen, in one or two sentences. */
  description: string
  /** The verb of the button: « Rename », « Suspend ». */
  submitLabel: string
  /** What the other button says once there is nothing left to give up: « Close ». */
  closeLabel?: string | undefined
  isDestructive?: boolean | undefined
  isPending: boolean
  /** Why the last try failed. */
  error?: string | undefined
  onSubmit: () => void
  onClose: () => void
  children?: ReactNode
}

/** A question asked over the page before an action that needs an answer. Mount it to open it. */
export function FormDialog({
  title,
  description,
  submitLabel,
  closeLabel = t`Cancel`,
  isDestructive = false,
  isPending,
  error,
  onSubmit,
  onClose,
  children,
}: Readonly<FormDialogProps>) {
  return (
    <DialogFrame title={title} description={description} onClose={onClose}>
      <form
        onSubmit={(event) => {
          event.preventDefault()
          onSubmit()
        }}
      >
        {children}
        {error !== undefined && (
          <p role='alert' className='mt-3 text-destructive'>
            {error}
          </p>
        )}
        <div className='mt-5 flex justify-end gap-2'>
          <Button type='button' variant='outline' size='sm' className='font-medium max-[680px]:h-10' onClick={onClose}>
            {closeLabel}
          </Button>
          <Button
            type='submit'
            variant={isDestructive ? 'destructive' : 'default'}
            size='sm'
            className='font-medium max-[680px]:h-10'
            disabled={isPending}
          >
            {submitLabel}
          </Button>
        </div>
      </form>
    </DialogFrame>
  )
}
