import type { DuplicatedWorkResponse, MetricResponse, NovelInsightResponse, SourceInsightResponse } from '@/lib/api/schema'

export const PERIOD = { from: '2026-12-22', to: '2026-12-24', days: 28 }

const HOUR_MS = 3_600_000

export function metricAnswer(given: Partial<MetricResponse>): MetricResponse {
  return {
    kind: 'READERS',
    total: 0,
    previousTotal: null,
    daily: [1, 2, 3],
    previousDaily: [],
    trackedSince: '2026-11-01',
    ...given,
  }
}

export function novelAnswer(given: Partial<NovelInsightResponse>): NovelInsightResponse {
  return {
    novelId: 100,
    title: 'Shadow Slave',
    author: 'GuiltyThree',
    sources: ['chikari'],
    readers: 1,
    previousReaders: null,
    readingTimeMs: HOUR_MS,
    finishedChapters: 0,
    comments: 0,
    reactions: 0,
    libraryMembers: 0,
    duplicated: false,
    ...given,
  }
}

export function sourceAnswer(source: string, given: Partial<SourceInsightResponse> = {}): SourceInsightResponse {
  return {
    source,
    languages: ['en'],
    readers: metricAnswer({}),
    readingTimeMs: 0,
    finishedChapters: 0,
    novelsRead: 0,
    libraryNovels: 0,
    catalogueNovels: 0,
    addedLastWeek: 0,
    lastAddedAt: null,
    ...given,
  }
}

export function sheetAnswer(novelId: number, source: string, given: Partial<DuplicatedWorkResponse> = {}): DuplicatedWorkResponse {
  return { novelId, title: 'Shadow Slave', author: 'GuiltyThree', sources: [source], readers: 1, comments: 0, reviews: 0, ...given }
}
