import type { MessageDescriptor } from '@lingui/core'
import { i18n } from '@lingui/core'
import { msg } from '@lingui/core/macro'
import type { Tab } from '@/components/tab-bar/ui/tab-bar'
import type { Member } from '../../table/types/member.types'

export const SEGMENT_IDS = ['all', 'new', 'active', 'paused', 'gone', 'unread', 'suspended'] as const

export type Segment = (typeof SEGMENT_IDS)[number]

const SEGMENTS: Readonly<Record<Segment, { label: MessageDescriptor; holds: (member: Member) => boolean }>> = {
  all: { label: msg`All`, holds: () => true },
  new: { label: msg({ message: 'New', context: 'member segment' }), holds: ({ status }) => status === 'NEW' },
  active: { label: msg({ message: 'Active', context: 'member segment' }), holds: ({ status }) => status === 'ACTIVE' },
  paused: { label: msg`Paused`, holds: ({ status }) => status === 'PAUSED' },
  gone: { label: msg({ message: 'Gone', context: 'member segment' }), holds: ({ status }) => status === 'GONE' },
  unread: { label: msg`Never read`, holds: ({ opened }) => !opened },
  suspended: { label: msg({ message: 'Suspended', context: 'member segment' }), holds: ({ status }) => status === 'SUSPENDED' },
}

/** Each segment with its number of members. The one of the suspended shows only while it holds someone. */
export function segmentTabs(members: readonly Member[]): Tab<Segment>[] {
  return SEGMENT_IDS.map((id) => ({ id, label: i18n.t(SEGMENTS[id].label), count: members.filter(SEGMENTS[id].holds).length })).filter(
    ({ id, count }) => id !== 'suspended' || count > 0,
  )
}

/** The members of a segment whose pseudo holds the words typed. */
export function membersOf(members: readonly Member[], segment: Segment, words: string): Member[] {
  const wanted = words.trim().toLowerCase()

  return members.filter((member) => SEGMENTS[segment].holds(member) && member.pseudo.toLowerCase().includes(wanted))
}
