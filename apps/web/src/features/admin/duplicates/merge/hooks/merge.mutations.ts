import { useMutation, useQueryClient } from '@tanstack/react-query'
import { t } from '@lingui/core/macro'
import { useToast } from '@/components/toast/hooks/use-toast'
import { call } from '@/lib/api/api.call'
import { ApiError } from '@/lib/api/api.error'
import { under } from '@/lib/api/api.query'
import type { DuplicatedWorkResponse } from '@/lib/api/schema'
import { mergeReport, type Merge, type MergeOutcome } from '../lib/merge-report.formatters'

const reasonOf = (error: unknown) => (error instanceof ApiError ? error.message : t`The server does not answer.`)

/**
 * Merges the sheets one after the other, as the API takes a pair, and stops at the first refusal. What is merged by then
 * stays merged, so a refusal is part of the outcome and not a failure of the whole.
 */
async function mergeSheets({ kept, absorbed }: Merge): Promise<MergeOutcome> {
  const merged: DuplicatedWorkResponse[] = []

  for (const sheet of absorbed) {
    const body = { keptNovelId: kept.novelId, absorbedNovelId: sheet.novelId }
    const [answer] = await Promise.allSettled([call('post', '/api/admin/works/merge', { body })])

    if (answer.status === 'rejected') return { merged, refusal: reasonOf(answer.reason) }

    merged.push(sheet)
  }

  return { merged, refusal: null }
}

/**
 * Merges the sheets of a novel into one, says what was done, and reads every page of the admin space again. When nothing
 * could be merged, `data.refusal` says why and nothing else happens.
 */
export function useMergeSheets(onMerged: (merge: Merge, outcome: MergeOutcome) => void) {
  const client = useQueryClient()
  const show = useToast()

  return useMutation({
    mutationFn: mergeSheets,
    onSuccess: (outcome, merge) => {
      if (outcome.merged.length > 0) {
        show({ message: mergeReport(merge, outcome) })
        onMerged(merge, outcome)
      }

      // Not awaited: the page of an absorbed sheet is left before its novel is read again, and found missing.
      void client.invalidateQueries(under('/api/admin'))
    },
  })
}
