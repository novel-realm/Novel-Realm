import { createContext } from 'react'

export interface Toast {
  message: string
  /** Such as « Annuler ». The toast closes when it is chosen. */
  action?: { label: string; onSelect: () => void } | undefined
}

export const ToastContext = createContext<((toast: Toast) => void) | null>(null)
