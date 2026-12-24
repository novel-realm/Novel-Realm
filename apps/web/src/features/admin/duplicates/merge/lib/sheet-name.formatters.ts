import { t } from '@lingui/core/macro'
import type { DuplicatedWorkResponse } from '@/lib/api/schema'
import { formatSource } from '@/lib/format/sources.formatters'

/** What tells a sheet from the others of its novel: its sources, « Chikari + NovelBin ». */
export function sheetName({ sources }: DuplicatedWorkResponse): string {
  return sources.length === 0 ? t`No source` : sources.map(formatSource).join(' + ')
}
