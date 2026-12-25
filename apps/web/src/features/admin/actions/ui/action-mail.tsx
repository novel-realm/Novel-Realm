import { t } from '@lingui/core/macro'
import { useState } from 'react'
import { DialogFrame } from '@/components/form-dialog/ui/dialog-frame'
import { Button } from '@/components/primitives/button'
import { Blank } from '@/features/admin/frame'
import { formatMailState } from '../lib/mail-state.formatters'
import type { ModerationAction } from '../types/action.types'

/** Whether the member was told of an action, and the words they were sent. */
export function ActionMail({ action }: Readonly<{ action: ModerationAction }>) {
  const [isOpen, setIsOpen] = useState(false)
  const state = formatMailState(action)
  const { pseudo } = action

  const close = () => {
    setIsOpen(false)
  }

  if (state === null || action.mail === null) return <Blank />

  const { label, detail } = state

  return (
    <>
      <button
        type='button'
        aria-label={t`${label}: read the mail to ${pseudo}`}
        onClick={() => {
          setIsOpen(true)
        }}
        className='text-primary hover:underline'
      >
        {label}
      </button>
      {isOpen && (
        <DialogFrame title={t`Mail to ${pseudo}`} description={detail} onClose={close}>
          <p className='mt-3.5 max-h-[50vh] overflow-y-auto rounded-md border bg-muted px-3 py-2.5 whitespace-pre-line'>
            {action.mail.text}
          </p>
          <div className='mt-5 flex justify-end'>
            <Button type='button' variant='outline' size='sm' className='font-medium max-[680px]:h-10' onClick={close}>
              {t`Close`}
            </Button>
          </div>
        </DialogFrame>
      )}
    </>
  )
}
