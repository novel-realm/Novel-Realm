import { useState } from 'react'
import { plural, t } from '@lingui/core/macro'
import { FormDialog } from '@/components/form-dialog/ui/form-dialog'
import { FIELD_CLASSES, FormField } from '@/components/form-field/ui/form-field'
import type { DuplicatedNovelResponse, DuplicatedWorkResponse } from '@/lib/api/schema'
import { formatCount } from '@/lib/format/numbers.formatters'
import { useMergeSheets } from '../hooks/merge.mutations'
import { sheetName } from '../lib/sheet-name.formatters'

/** Two authors may be two novels that share a title: they are named before what cannot be undone. */
function describe(sheet: DuplicatedWorkResponse, { sameAuthor }: DuplicatedNovelResponse): string {
  const { readers, comments } = sheet
  const lines = [
    sheetName(sheet),
    plural(readers, { one: '# reader', other: '# readers' }),
    plural(comments, { one: '# comment', other: '# comments' }),
  ]

  return (sameAuthor || sheet.author === '' ? lines : [...lines, sheet.author]).join(', ')
}

interface MergeDialogProps {
  novel: DuplicatedNovelResponse
  /** Once sheets are merged, with the one that holds them and those that are gone. */
  onMerged?: ((keptId: number, goneIds: readonly number[]) => void) | undefined
  onClose: () => void
}

/** Asks which sheet of a novel keeps the others, the most discussed one to begin with, and merges them. */
export function MergeDialog({ novel, onMerged, onClose }: Readonly<MergeDialogProps>) {
  const [chosen, setChosen] = useState<string | null>(null)
  const kept = novel.works.find(({ novelId }) => String(novelId) === chosen) ?? novel.works[0]

  const merge = useMergeSheets((done, { merged }) => {
    onClose()
    onMerged?.(
      done.kept.novelId,
      merged.map(({ novelId }) => novelId),
    )
  })

  if (kept === undefined) return null

  const { title } = novel
  const count = formatCount(novel.works.length)

  return (
    <FormDialog
      title={t`Merge ${title}`}
      description={t`The ${count} entries will then share the same comments and reviews. Each keeps its source and progress. This action cannot be undone.`}
      submitLabel={t`Merge`}
      isPending={merge.isPending}
      error={merge.data?.refusal ?? undefined}
      onSubmit={() => {
        merge.mutate({ title: novel.title, kept, absorbed: novel.works.filter((sheet) => sheet !== kept) })
      }}
      onClose={onClose}
    >
      <FormField label={t`Entry to keep`}>
        <select
          className={FIELD_CLASSES}
          value={kept.novelId}
          onChange={(event) => {
            setChosen(event.target.value)
          }}
        >
          {novel.works.map((sheet) => (
            <option key={sheet.novelId} value={sheet.novelId}>
              {describe(sheet, novel)}
            </option>
          ))}
        </select>
      </FormField>
    </FormDialog>
  )
}
