import { plural, t } from '@lingui/core/macro'
import { FactStrip } from '@/components/fact-list/ui/fact-strip'
import { Blank } from '@/features/admin/frame'
import type { NovelInsightDetailResponse } from '@/lib/api/schema'
import { formatCount, formatDecimal } from '@/lib/format/numbers.formatters'
import { formatSource } from '@/lib/format/sources.formatters'
import { sheetsOf } from '../../sheets/lib/sheets.mappers'

export function NovelFacts({ novel }: Readonly<{ novel: NovelInsightDetailResponse }>) {
  const sheets = sheetsOf(novel.sheets)
  const sources = [...new Set(novel.sheets.map(({ source }) => source))]

  const { openedMembers, libraryMembers } = novel
  const rating = novel.rating === null ? null : formatDecimal(novel.rating)
  const sheetCount = formatCount(sheets.length)

  return (
    <FactStrip
      facts={[
        { label: t`Author`, value: novel.author === '' ? <Blank /> : novel.author },
        { label: t`Chapters`, value: formatCount(novel.chapters) },
        { label: t`Rating`, value: rating === null ? <Blank /> : t`${rating} out of 5` },
        { label: t`Opened by`, value: plural(openedMembers, { one: '# member', other: '# members' }) },
        { label: t`In library`, value: plural(libraryMembers, { one: '# member', other: '# members' }) },
        { label: t`Sources`, value: sources.length === 0 ? <Blank /> : sources.map(formatSource).join(', ') },
        {
          label: t`Entries`,
          value: sheets.length > 1 ? <span className='text-warning'>{t`${sheetCount}, to merge`}</span> : '1',
        },
      ]}
    />
  )
}
