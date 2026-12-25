import type { MessageDescriptor } from '@lingui/core'
import { msg } from '@lingui/core/macro'
import type { MetricKind } from '../types/metric.types'

export const METRIC_LABELS: Readonly<Record<MetricKind, MessageDescriptor>> = {
  READERS: msg`Readers`,
  READING_TIME: msg`Reading time`,
  FINISHED_CHAPTERS: msg`Chapters finished`,
  NOVELS_READ: msg`Novels read`,
  READING_DAYS: msg`Days read`,
  TIME_PER_READER: msg`Time per reader`,
  TIME_PER_READING_DAY: msg`Time per day read`,
  NEW_MEMBERS: msg`New members`,
  MESSAGES: msg`Messages`,
  WRITERS: msg`Writers`,
  PASSAGE_COMMENTS: msg`On a passage`,
  CHAPTER_COMMENTS: msg`On a chapter`,
  REVIEWS: msg`Reviews`,
  FEED_MESSAGES: msg`Feed posts`,
  REACTIONS: msg`Reactions`,
  QUOTES: msg`Quotes kept`,
}

/** The figures that are a time; the others are counts. */
export const DURATION_KINDS: ReadonlySet<MetricKind> = new Set(['READING_TIME', 'TIME_PER_READER', 'TIME_PER_READING_DAY'])
