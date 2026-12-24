import { t } from '@lingui/core/macro'
import { addressOf } from '@/lib/api/api.call'

interface CasePicturesProps {
  /** The report that holds them. */
  reportId: number
  count: number
}

/** The pictures sent with a report, each opening in full in its own tab. */
export function CasePictures({ reportId, count }: Readonly<CasePicturesProps>) {
  const positions = Array.from({ length: count }, (_, position) => position)
  const total = String(count)

  return (
    <div className='mt-2 flex flex-wrap gap-2'>
      {positions.map((position) => {
        const address = addressOf('/api/admin/reports/submissions/{id}/images/{position}', { id: reportId, position })

        const rank = String(position + 1)

        return (
          <a key={position} href={address} target='_blank' rel='noreferrer' className='block overflow-hidden rounded-md border'>
            <img src={address} alt={t`Attachment ${rank} of ${total}`} className='h-40 max-w-full object-contain' />
          </a>
        )
      })}
    </div>
  )
}
