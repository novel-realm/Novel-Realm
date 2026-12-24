import type { NovelSheetResponse } from '@/lib/api/schema'

/** A sheet of the catalogue: its sources share one discussion, which another sheet of the same novel does not see. */
export interface Sheet {
  novelId: number
  sources: string[]
  languages: string[]
  readers: number
  comments: number
  reviews: number
}

/** The API gives a line per edition, with the comments of the edition and the reviews of its whole sheet. */
function sheetOf(novelId: number, editions: readonly NovelSheetResponse[]): Sheet {
  return {
    novelId,
    sources: [...new Set(editions.map(({ source }) => source))],
    languages: [...new Set(editions.map(({ language }) => language))],
    readers: editions.reduce((total, { readers }) => total + readers, 0),
    comments: editions.reduce((total, { comments }) => total + comments, 0),
    reviews: Math.max(...editions.map(({ reviews }) => reviews)),
  }
}

/** The sheets that hold a novel, in the order of the API: more than one, and they wait to be merged. */
export function sheetsOf(editions: readonly NovelSheetResponse[]): Sheet[] {
  const ids = [...new Set(editions.map(({ novelId }) => novelId))]

  return ids.map((id) =>
    sheetOf(
      id,
      editions.filter(({ novelId }) => novelId === id),
    ),
  )
}
