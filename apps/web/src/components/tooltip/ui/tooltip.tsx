import { Tooltip as RadixTooltip } from 'radix-ui'
import type { ReactNode } from 'react'

const DELAY_MS = 250

interface TooltipProps {
  label: string
  side: 'bottom' | 'right'
  /** One element, which already says the same to a screen reader. */
  children: ReactNode
}

/** The name of a button that is only an icon, under the pointer or the focus. */
export function Tooltip({ label, side, children }: Readonly<TooltipProps>) {
  return (
    <RadixTooltip.Provider delayDuration={DELAY_MS}>
      <RadixTooltip.Root>
        <RadixTooltip.Trigger asChild>{children}</RadixTooltip.Trigger>
        <RadixTooltip.Portal>
          <RadixTooltip.Content
            side={side}
            sideOffset={7}
            className='z-30 rounded-md border bg-background px-2 py-1 text-xs font-medium shadow-float'
          >
            {label}
          </RadixTooltip.Content>
        </RadixTooltip.Portal>
      </RadixTooltip.Root>
    </RadixTooltip.Provider>
  )
}
