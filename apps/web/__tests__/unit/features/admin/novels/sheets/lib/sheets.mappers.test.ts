import { describe, expect, it } from 'vitest'
import { sheetsOf } from '@/features/admin/novels/sheets/lib/sheets.mappers'
import type { NovelSheetResponse } from '@/lib/api/schema'

function edition(novelId: number, source: string, given: Partial<NovelSheetResponse> = {}): NovelSheetResponse {
  return { novelId, source, language: 'en', readers: 0, comments: 0, reviews: 0, current: false, ...given }
}

describe('sheetsOf', () => {
  it('joins the editions of one sheet, whose reviews each edition repeats', () => {
    const editions = [
      edition(1, 'chikari', { readers: 48, comments: 130, reviews: 8 }),
      edition(1, 'novelfrance', { language: 'fr', readers: 5, comments: 4, reviews: 8 }),
    ]

    expect(sheetsOf(editions)).toEqual([
      { novelId: 1, sources: ['chikari', 'novelfrance'], languages: ['en', 'fr'], readers: 53, comments: 134, reviews: 8 },
    ])
  })

  it('keeps the sheets apart, in the order of the API', () => {
    const sheets = sheetsOf([edition(2, 'novelbin'), edition(1, 'chikari'), edition(2, 'novelbin', { language: 'fr' })])

    expect(sheets.map(({ novelId, sources }) => [novelId, sources])).toEqual([
      [2, ['novelbin']],
      [1, ['chikari']],
    ])
  })
})
