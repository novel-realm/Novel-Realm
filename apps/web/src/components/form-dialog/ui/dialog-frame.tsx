import { Dialog } from 'radix-ui'
import type { ReactNode } from 'react'

interface DialogFrameProps {
  title: string
  description: string
  onClose: () => void
  children: ReactNode
}

/** A window over the page, under its title and a sentence or two. Mount it to open it. */
export function DialogFrame({ title, description, onClose, children }: Readonly<DialogFrameProps>) {
  return (
    <Dialog.Root
      open
      onOpenChange={() => {
        onClose()
      }}
    >
      <Dialog.Portal>
        <Dialog.Overlay className='fixed inset-0 z-30 bg-(--scrim)' />
        <Dialog.Content className='fixed top-1/2 left-1/2 z-30 w-[min(420px,calc(100vw-32px))] -translate-1/2 rounded-lg border bg-background px-5 pt-[18px] pb-5 shadow-float'>
          <Dialog.Title className='text-[15px] font-semibold tracking-[-0.02em]'>{title}</Dialog.Title>
          <Dialog.Description className='mt-1.5 text-muted-foreground'>{description}</Dialog.Description>
          {children}
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  )
}
