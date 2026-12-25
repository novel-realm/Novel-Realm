import { t } from '@lingui/core/macro'
import { useHideMessage } from '../hooks/messages.mutations'
import type { Message } from '../types/message.types'

/** Hides a message at once. It shows with its row under the pointer, and always on a screen without one. */
export function HideMessageButton({ message }: Readonly<{ message: Message }>) {
  const hide = useHideMessage()
  const { pseudo } = message

  return (
    <button
      type='button'
      aria-label={t`Hide message from ${pseudo}`}
      disabled={hide.isPending}
      onClick={() => {
        hide.mutate({ kind: message.kind, id: message.id })
      }}
      className='text-muted-foreground opacity-0 group-hover:opacity-100 hover:text-destructive focus-visible:opacity-100 max-[680px]:h-10 [@media(hover:none)]:opacity-100'
    >
      {t`Hide`}
    </button>
  )
}
