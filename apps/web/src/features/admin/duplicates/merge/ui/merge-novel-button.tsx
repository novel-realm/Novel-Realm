import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { AsyncRegion } from '@/components/async-region/ui/async-region'
import { paths } from '@/lib/routing/paths.constants'
import { duplicatesQuery } from '../hooks/duplicates.queries'
import { MergeButton } from './merge-button'
import { MergeDialog } from './merge-dialog'

/** Merges the sheets of a novel from its own page, which moves to the sheet kept when its own is gone. */
export function MergeNovelButton({ novelId }: Readonly<{ novelId: number }>) {
  const navigate = useNavigate()
  const read = useQuery(duplicatesQuery)
  const [isAsking, setAsking] = useState(false)

  return (
    <AsyncRegion read={read} pending={null} failed={(error) => <span className='text-destructive'>{error.message}</span>}>
      {({ novels }) => {
        const novel = novels.find(({ works }) => works.some((sheet) => sheet.novelId === novelId))

        if (novel === undefined) return null

        return (
          <>
            <MergeButton
              title={novel.title}
              onClick={() => {
                setAsking(true)
              }}
            />
            {isAsking && (
              <MergeDialog
                novel={novel}
                onMerged={(keptId, goneIds) => {
                  if (goneIds.includes(novelId)) void navigate(paths.admin.novel(keptId), { replace: true })
                }}
                onClose={() => {
                  setAsking(false)
                }}
              />
            )}
          </>
        )
      }}
    </AsyncRegion>
  )
}
