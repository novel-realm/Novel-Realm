import { Download04Icon } from '@hugeicons/core-free-icons'
import { Icon } from '@/components/icon/ui/icon'
import { Button } from '@/components/primitives/button'
import { useLanguage } from '../../language/hooks/use-language'
import { DOWNLOAD_COPY } from '../constants/download.constants'
import { DownloadLink } from './download-link'

export function DownloadButton() {
  const { language } = useLanguage()

  return (
    <Button asChild className='h-14.5 gap-2.5 rounded-full px-7 text-lg font-bold hover:-translate-y-0.5'>
      <DownloadLink>
        <Icon icon={Download04Icon} strokeWidth={2.4} className='size-5' />
        {DOWNLOAD_COPY[language].action}
      </DownloadLink>
    </Button>
  )
}
