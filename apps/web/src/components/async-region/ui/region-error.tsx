import { t } from '@lingui/core/macro'

interface RegionErrorProps {
  message: string
  /** Offers a retry button when given. */
  onRetry?: (() => void) | undefined
}

/** A read that failed: its message, announced to screen readers, and a way to try again. */
export function RegionError({ message, onRetry }: Readonly<RegionErrorProps>) {
  return (
    <div role='alert' className='flex flex-wrap items-center gap-x-4 gap-y-1 py-[34px]'>
      <span className='text-destructive'>{message}</span>
      {onRetry !== undefined && (
        <button type='button' onClick={onRetry} className='font-medium text-primary underline-offset-[3px] hover:underline'>
          {t`Try again`}
        </button>
      )}
    </div>
  )
}
