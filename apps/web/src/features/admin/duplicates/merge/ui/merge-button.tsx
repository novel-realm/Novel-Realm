import { t } from '@lingui/core/macro'
import { Button } from '@/components/primitives/button'

interface MergeButtonProps {
  /** The novel whose sheets it merges, for screen readers. */
  title: string
  onClick: () => void
}

export function MergeButton({ title, onClick }: Readonly<MergeButtonProps>) {
  return (
    <Button variant='outline' size='sm' aria-label={t`Merge ${title}`} className='font-medium max-[680px]:h-10' onClick={onClick}>
      {t`Merge`}
    </Button>
  )
}
