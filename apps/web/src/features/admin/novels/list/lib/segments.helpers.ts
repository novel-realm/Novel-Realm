import { i18n } from '@lingui/core'
import type { MessageDescriptor } from '@lingui/core'
import { msg } from '@lingui/core/macro'
import type { Tab } from '@/components/tab-bar/ui/tab-bar'
import type { NovelInsightResponse } from '@/lib/api/schema'
import { changeInPercent } from '@/lib/format/numbers.formatters'

export type NovelSegment = 'all' | 'rising' | 'falling' | 'duplicated'

const changeOf = (novel: NovelInsightResponse) => changeInPercent(novel.readers, novel.previousReaders) ?? 0

const SEGMENTS: readonly { id: NovelSegment; label: MessageDescriptor; holds: (novel: NovelInsightResponse) => boolean }[] = [
  { id: 'all', label: msg`All`, holds: () => true },
  { id: 'rising', label: msg`Rising`, holds: (novel) => changeOf(novel) > 0 },
  { id: 'falling', label: msg`Falling`, holds: (novel) => changeOf(novel) < 0 },
  { id: 'duplicated', label: msg`Duplicated`, holds: (novel) => novel.duplicated },
]

const DIACRITICS = /\p{Diacritic}/gu

/** A text as people type it: without accents, capitals or curly apostrophes. */
function plain(text: string): string {
  return text.normalize('NFD').replace(DIACRITICS, '').replaceAll('’', "'").toLowerCase()
}

/** Each segment with its number of novels. */
export function segmentTabs(novels: readonly NovelInsightResponse[]): Tab<NovelSegment>[] {
  return SEGMENTS.map(({ id, label, holds }) => ({ id, label: i18n.t(label), count: novels.filter(holds).length }))
}

/** The novels of a segment whose title or author holds the words typed. */
export function novelsOf(novels: readonly NovelInsightResponse[], segment: NovelSegment, words: string): NovelInsightResponse[] {
  const holds = SEGMENTS.find(({ id }) => id === segment)?.holds ?? (() => true)
  const wanted = plain(words.trim())

  return novels.filter((novel) => holds(novel) && plain(`${novel.title} ${novel.author ?? ''}`).includes(wanted))
}
