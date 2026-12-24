import { t } from '@lingui/core/macro'
import type { DuplicatedWorkResponse } from '@/lib/api/schema'
import { formatCount } from '@/lib/format/numbers.formatters'
import { sheetName } from './sheet-name.formatters'

export interface Merge {
  title: string
  kept: DuplicatedWorkResponse
  absorbed: readonly DuplicatedWorkResponse[]
}

export interface MergeOutcome {
  merged: readonly DuplicatedWorkResponse[]
  /** Why the merge stopped before its end, null when every sheet is merged. */
  refusal: string | null
}

const names = (sheets: readonly DuplicatedWorkResponse[]) => sheets.map(sheetName).join(', ')

/** What was done, and what was not once the API refused a sheet. */
export function mergeReport({ title, kept, absorbed }: Merge, { merged, refusal }: MergeOutcome): string {
  if (refusal === null) {
    const count = formatCount(absorbed.length + 1)

    return t`${title}: ${count} entries merged`
  }

  const apart = absorbed.filter((sheet) => !merged.includes(sheet))

  const keptName = sheetName(kept)
  const mergedNames = names(merged)
  const apartNames = names(apart)

  return t`${title}: merge stopped. With ${keptName}: ${mergedNames}. Still apart: ${apartNames}. ${refusal}`
}
