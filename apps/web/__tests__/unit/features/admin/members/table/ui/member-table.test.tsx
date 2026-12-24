import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { MemberTable } from '@/features/admin/members'
import { memberWith } from '../../../../../../support/admin-members'
import { renderWithClient } from '../../../../../../support/render-with-client'

const pseudos = () => screen.getAllByRole('link').map((link) => link.textContent)

describe('MemberTable', () => {
  it('leads each member to their page and draws the days they read', () => {
    renderWithClient(<MemberTable members={[memberWith()]} />)

    expect(screen.getByRole('link', { name: 'Moonquill' })).toHaveAttribute('href', '/admin/membres/120')
    expect(screen.getByRole('img', { name: /^2\sjours de lecture sur 4$/ })).toBeInTheDocument()
    expect(screen.getByRole('cell', { name: '30 juil.' })).toBeInTheDocument()
  })

  it('tells apart a private profile, a member who never read and one whose novel is unknown', () => {
    renderWithClient(
      <MemberTable
        members={[
          memberWith({ id: 1, privateProfile: true, lastNovelTitle: null }),
          memberWith({ id: 2, opened: false, privateProfile: true, lastNovelTitle: null, lastSource: null, appVersion: null }),
          memberWith({ id: 3, lastNovelTitle: null }),
        ]}
      />,
    )

    expect(screen.getByRole('cell', { name: 'Profil privé' })).toBeInTheDocument()
    expect(screen.getByRole('cell', { name: 'Jamais lu' })).toBeInTheDocument()
    expect(screen.getAllByRole('cell', { name: '—' })).toHaveLength(3)
  })

  it('sorts the versions by number, the newest first, and leaves the unknown one last', async () => {
    renderWithClient(
      <MemberTable
        members={[
          memberWith({ id: 1, pseudo: 'Ash', appVersion: '1.9.2' }),
          memberWith({ id: 2, pseudo: 'Bo', appVersion: null }),
          memberWith({ id: 3, pseudo: 'Cinder', appVersion: '1.13.0' }),
        ]}
      />,
    )
    await userEvent.click(screen.getByRole('button', { name: 'Version' }))

    expect(pseudos()).toEqual(['Cinder', 'Ash', 'Bo'])
  })

  it.each([
    ['Membre', 'Ash'],
    ['Statut', 'Ash'],
    ['Inscrit', 'Ash'],
    ['Dernière visite', 'Ash'],
    ['Jours lus', 'Zephyr'],
    ['Temps lu', 'Zephyr'],
    ['Chapitres', 'Zephyr'],
    ['En bibliothèque', 'Zephyr'],
    ['Source', 'Ash'],
    ['Messages', 'Zephyr'],
  ])('sorts by %s, from the greatest number or from the first word and date', async (label, first) => {
    const early = { joinedAt: '2026-01-02T10:00:00Z', lastSeenAt: '2026-02-03T10:00:00Z', lastSource: 'chikari' }
    const less = { readingDays: 1, readingTimeMs: 60_000, finishedChapters: 2, libraryNovels: 1, messages: 0 }
    const members = [
      memberWith({ id: 1, pseudo: 'Zephyr', status: 'GONE', lastSource: 'royalroad' }),
      memberWith({ id: 2, pseudo: 'Ash', ...early, ...less }),
    ]

    renderWithClient(<MemberTable members={first === 'Ash' ? members : members.toReversed()} />)
    expect(pseudos()[0]).not.toBe(first)

    await userEvent.click(screen.getByRole('button', { name: label }))
    expect(pseudos()[0]).toBe(first)
  })

  it('shows the first ten alone in an excerpt', () => {
    const members = Array.from({ length: 12 }, (_, index) => memberWith({ id: index + 1, pseudo: `Lecteur ${String(index + 1)}` }))

    renderWithClient(<MemberTable members={members} isExcerpt />)

    expect(pseudos()).toHaveLength(10)
    expect(screen.queryByRole('button', { name: 'Page suivante' })).not.toBeInTheDocument()
  })
})
