import { useEffect, useState, type ReactNode } from 'react'
import { ToastContext, type Toast } from './toast.context'

/** Long enough to read the message and to reach its button. */
const SHOWN_MS = 8000

export function ToastProvider({ children }: Readonly<{ children: ReactNode }>) {
  const [toast, setToast] = useState<Toast | null>(null)

  useEffect(() => {
    if (toast === null) return undefined

    const timer = setTimeout(() => {
      setToast(null)
    }, SHOWN_MS)

    return () => {
      clearTimeout(timer)
    }
  }, [toast])

  return (
    <ToastContext value={setToast}>
      {children}
      <div role='status' className='pointer-events-none fixed inset-x-4 bottom-6 z-40 flex justify-center'>
        {toast !== null && (
          <div className='pointer-events-auto flex max-w-full gap-5 rounded-lg bg-foreground px-3.5 py-2.5 text-background'>
            <span>{toast.message}</span>
            {toast.action !== undefined && (
              <button
                type='button'
                className='font-semibold underline underline-offset-[3px]'
                onClick={() => {
                  toast.action?.onSelect()
                  setToast(null)
                }}
              >
                {toast.action.label}
              </button>
            )}
          </div>
        )}
      </div>
    </ToastContext>
  )
}
