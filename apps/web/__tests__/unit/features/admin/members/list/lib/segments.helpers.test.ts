import { expect, it } from 'vitest'
import { membersOf, segmentTabs } from '@/features/admin/members/list/lib/segments.helpers'
import { memberWith } from '../../../../../../support/admin-members'

const members = [
  memberWith({ id: 1, pseudo: 'Nightwolf', status: 'ACTIVE' }),
  memberWith({ id: 2, pseudo: 'Embercrow', status: 'NEW', opened: false }),
  memberWith({ id: 3, pseudo: 'Nightreader', status: 'GONE', opened: false }),
]

it('counts the members of each segment and leaves the suspended out while there is none', () => {
  expect(segmentTabs(members).map(({ label, count }) => `${label} ${String(count)}`)).toEqual([
    'Tous 3',
    'Nouveaux 1',
    'Actifs 1',
    'En pause 0',
    'Partis 1',
    'Jamais lu 2',
  ])
})

it('offers the segment of the suspended once it holds someone', () => {
  const tabs = segmentTabs([...members, memberWith({ id: 4, status: 'SUSPENDED' })])

  expect(tabs.at(-1)).toEqual({ id: 'suspended', label: 'Suspendus', count: 1 })
})

it('finds a pseudo inside a segment, whatever the case and the spaces around the words', () => {
  expect(membersOf(members, 'all', ' NIGHT ').map(({ pseudo }) => pseudo)).toEqual(['Nightwolf', 'Nightreader'])
  expect(membersOf(members, 'unread', 'night').map(({ pseudo }) => pseudo)).toEqual(['Nightreader'])
})
