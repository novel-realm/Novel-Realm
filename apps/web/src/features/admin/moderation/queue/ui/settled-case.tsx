import { useQueryClient } from '@tanstack/react-query'
import { t } from '@lingui/core/macro'
import { useEffect } from 'react'
import { exact } from '@/lib/api/api.query'

/** In place of a case somebody else settled since the list was read, which reads again. */
export function SettledCase({ message, onLeave }: Readonly<{ message: string; onLeave: () => void }>) {
  const client = useQueryClient()

  useEffect(() => {
    void client.invalidateQueries(exact('/api/admin/moderation/cases'))
  }, [client])

  return (
    <div role='alert' className='flex flex-wrap items-center gap-x-4 gap-y-1 py-[34px]'>
      {message}
      <button type='button' onClick={onLeave} className='font-medium text-primary underline-offset-[3px] hover:underline'>
        {t`See the next case`}
      </button>
    </div>
  )
}
