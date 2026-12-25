import { use } from 'react'
import { InvariantError } from '@/lib/errors/invariant-error'
import { ToastContext } from '../state/toast.context'

/** Shows a short message at the bottom of the page; the next one replaces it. */
export function useToast() {
  const show = use(ToastContext)

  if (show === null) throw new InvariantError('useToast is read outside ToastProvider')

  return show
}
