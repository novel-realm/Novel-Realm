import type { ApiResponse } from '@/lib/api/api.call'

type Member = ApiResponse<'/api/admin/insight/members', 'get'>['members'][number]
type MemberDetail = ApiResponse<'/api/admin/insight/members/{id}', 'get'>
type ModerationAction = ApiResponse<'/api/admin/moderation/actions', 'get'>['actions'][number]

export const period = { days: 28, from: '2026-11-27', to: '2026-12-24' }

/** A member who reads and writes, with what a test changes of them. */
export function memberWith(changes: Partial<Member> = {}): Member {
  return {
    id: 120,
    pseudo: 'Moonquill',
    status: 'ACTIVE',
    joinedAt: '2026-07-30T10:00:00Z',
    lastSeenAt: new Date().toISOString(),
    opened: true,
    recentDays: [0, 60_000, 0, 120_000],
    readingDays: 20,
    readingTimeMs: 3_600_000,
    finishedChapters: 100,
    libraryNovels: 3,
    lastNovelTitle: 'Shadow Slave',
    privateProfile: false,
    lastSource: 'chikari',
    messages: 4,
    appVersion: '1.13.0',
    ...changes,
  }
}

/** The page of that member, without a novel nor a figure unless the test gives some. */
export function memberDetailWith(changes: Partial<MemberDetail> = {}): MemberDetail {
  return {
    period,
    member: memberWith(),
    language: 'fr',
    sources: ['chikari', 'royalroad'],
    notificationsEnabled: true,
    team: false,
    passwordAccount: true,
    suspension: null,
    writtenMessages: 0,
    metrics: [],
    novels: [],
    ...changes,
  }
}

/** A line of the log about that member. */
export function actionWith(changes: Partial<ModerationAction> = {}): ModerationAction {
  return {
    id: 7,
    kind: 'SUSPENDED',
    memberId: 120,
    pseudo: 'Moonquill',
    reason: null,
    detail: null,
    suspension: null,
    admin: 'Kaelis',
    doneAt: '2026-12-20T10:00:00Z',
    undoneAt: null,
    undoable: true,
    mail: null,
    ...changes,
  }
}
