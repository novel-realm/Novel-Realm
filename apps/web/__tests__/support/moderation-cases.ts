import type {
  ModerationActionResponse,
  ModerationCaseDetailResponse,
  ModerationCaseResponse,
  ThreadLineResponse,
  WrittenMessageResponse,
} from '@/lib/api/schema'

const HOUR_MS = 3_600_000
const hoursAgo = (hours: number) => new Date(Date.now() - hours * HOUR_MS).toISOString()

const lineOf = (pseudo: string, body: string | null, reported = false): ThreadLineResponse => ({ memberId: 90, pseudo, body, reported })

const REPLY: ModerationCaseResponse = {
  id: 11,
  kind: 'REPLY',
  reason: 'HARASSMENT',
  excerpt: 'Arrête d’écrire ici.',
  memberId: 1,
  pseudo: 'Zeph',
  reports: 1,
  reportedAt: hoursAgo(50),
}

const POST: ModerationCaseResponse = {
  id: 12,
  kind: 'POST',
  reason: 'SPOILER',
  excerpt: 'Le héros meurt à la fin.',
  memberId: 2,
  pseudo: 'Arcadia',
  reports: 2,
  reportedAt: hoursAgo(3),
}

const CONVERSATION: ModerationCaseResponse = {
  id: 13,
  kind: 'CONVERSATION',
  reason: 'SPAM',
  excerpt: null,
  memberId: 3,
  pseudo: 'Brume',
  reports: 1,
  reportedAt: hoursAgo(0.5),
}

/** A reply, a post and a private conversation, the oldest first. */
export const CASES: readonly ModerationCaseResponse[] = [REPLY, POST, CONVERSATION]

export const REPLY_CASE: ModerationCaseDetailResponse = {
  summary: REPLY,
  novelId: null,
  novelTitle: null,
  chapter: null,
  chapters: 0,
  thread: [lineOf('Mirobole', 'Cet arc traîne un peu, non ?'), lineOf('Zeph', REPLY.excerpt, true), lineOf('Ferro', null)],
  reports: [
    {
      id: 101,
      memberId: 7,
      pseudo: 'Mirobole',
      reason: 'HARASSMENT',
      detail: 'Troisième fois cette semaine.',
      readUpTo: null,
      sentAt: hoursAgo(50),
    },
  ],
  images: 0,
  member: { id: 1, pseudo: 'Zeph', joinedAt: '2026-07-23T10:00:00Z', messages: 11, sanctions: 1, suspension: null },
  moves: ['HIDE', 'WARN', 'DISMISS'],
}

export const POST_CASE: ModerationCaseDetailResponse = {
  summary: POST,
  novelId: 9,
  novelTitle: 'Shadow Slave',
  chapter: 0,
  chapters: 551,
  thread: [lineOf('Arcadia', POST.excerpt, true)],
  reports: [
    { id: 102, memberId: 8, pseudo: 'Hadriel', reason: 'SPOILER', detail: null, readUpTo: 80, sentAt: hoursAgo(3) },
    { id: 103, memberId: 7, pseudo: 'Mirobole', reason: 'SPOILER', detail: 'Merci bien.', readUpTo: null, sentAt: hoursAgo(1) },
  ],
  images: 2,
  member: { id: 2, pseudo: 'Arcadia', joinedAt: '2026-08-06T10:00:00Z', messages: 1240, sanctions: 0, suspension: null },
  moves: ['HIDE_UNTIL_CHAPTER', 'HIDE', 'WARN', 'DISMISS'],
}

export const CONVERSATION_CASE: ModerationCaseDetailResponse = {
  summary: CONVERSATION,
  novelId: null,
  novelTitle: null,
  chapter: null,
  chapters: 0,
  thread: [],
  reports: [{ id: 104, memberId: 6, pseudo: 'Petitchat', reason: 'SPAM', detail: null, readUpTo: null, sentAt: hoursAgo(0.5) }],
  images: 0,
  member: {
    id: 3,
    pseudo: 'Brume',
    joinedAt: '2026-08-11T10:00:00Z',
    messages: 4,
    sanctions: 0,
    suspension: { id: 5, reason: 'SPAM', startedAt: '2026-12-20T10:00:00Z', endsAt: '2027-01-19T10:00:00Z' },
  },
  moves: ['WARN', 'DISMISS'],
}

/** A message hidden for harassment, as the log writes it. */
export const HIDDEN_MESSAGE: ModerationActionResponse = {
  id: 200,
  kind: 'HID_MESSAGE',
  memberId: 1,
  pseudo: 'Zeph',
  reason: 'HARASSMENT',
  detail: null,
  suspension: null,
  admin: 'Kaelis',
  doneAt: '2026-12-20T10:00:00Z',
  undoneAt: null,
  undoable: true,
  mail: { text: 'Your message has been hidden.', sentAt: '2026-12-20T10:03:00Z', waiting: false },
}

export const WRITTEN_MESSAGE: WrittenMessageResponse = {
  id: 1,
  kind: 'PASSAGE_COMMENT',
  memberId: 1,
  pseudo: 'Zeph',
  body: 'Ce combat est incroyable.',
  novelId: 9,
  novelTitle: 'Shadow Slave',
  chapter: 388,
  rating: null,
  spoiler: false,
  hidden: false,
  writtenAt: '2026-12-01T10:00:00Z',
}
