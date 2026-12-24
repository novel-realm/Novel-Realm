import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route, Routes } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AdminPage } from '@/features/admin/frame'
import { AdminShell } from '@/features/admin/shell'
import { AdminSpace } from '@/features/admin/space'
import { renderWithClient } from '../../../../../../support/render-with-client'
import { stubApi } from '../../../../../../support/stub-api'

const CASE = {
  id: 1,
  kind: 'POST',
  memberId: 3,
  pseudo: 'brume',
  reason: 'SPAM',
  reports: 1,
  reportedAt: '2026-12-24T10:00:00Z',
  excerpt: '',
}

function openShell(cases: readonly object[] = []) {
  const fetchMock = stubApi({
    'GET /api/users/me': { pseudo: 'lune', admin: true },
    'GET /api/admin/moderation/cases': { items: cases, nextCursor: null },
    'GET /api/admin/insight/search': {
      members: [{ id: 3, pseudo: 'brume' }],
      novels: [{ id: 7, title: 'Les Brumes', author: 'A. Marin' }],
    },
    'POST /api/auth/logout': null,
  })

  const { unmount } = renderWithClient(
    <AdminSpace>
      <Routes>
        <Route path='/admin/connexion' element={<p>Connexion</p>} />
        <Route path='/admin/membres/3' element={<p>Fiche de brume</p>} />
        <Route
          path='*'
          element={
            <AdminShell>
              <AdminPage title='Romans'>Contenu</AdminPage>
            </AdminShell>
          }
        />
      </Routes>
    </AdminSpace>,
  )

  return { fetchMock, unmount }
}

afterEach(() => {
  localStorage.clear()
  vi.unstubAllGlobals()
})

describe('AdminShell', () => {
  it('counts what waits beside the moderation, and nowhere else', async () => {
    openShell([CASE])

    await screen.findByText('à traiter')
    expect(screen.getByRole('link', { name: /^Modération/ })).toHaveTextContent('Modération1 à traiter')
    expect(screen.getByRole('link', { name: 'Doublons' })).toBeInTheDocument()
    expect(document.title).toBe('Romans · Novel Realm')
  })

  it('finds a member from the keyboard', async () => {
    openShell()
    await userEvent.keyboard('{Control>}k{/Control}')
    await userEvent.type(screen.getByRole('combobox'), 'brum')

    expect(await screen.findByRole('option', { name: /^Les Brumes/ })).toBeInTheDocument()
    expect(screen.getByRole('option', { name: /^brume/ })).toHaveAttribute('aria-selected', 'true')

    await userEvent.keyboard('{ArrowDown}{ArrowDown}{Enter}')
    expect(screen.getByText('Fiche de brume')).toBeInTheDocument()
  })

  it('offers the pages before anything is typed, and says when nothing matches', async () => {
    openShell()
    await userEvent.click(within(screen.getAllByRole('banner')[0] as HTMLElement).getByRole('button', { name: /Chercher/ }))
    expect(screen.getAllByRole('option')).toHaveLength(9)

    await userEvent.type(screen.getByRole('combobox'), 'x')
    expect(await screen.findByText('Rien à ce nom.')).toBeInTheDocument()
  })

  it('keeps the theme chosen on this browser', async () => {
    openShell()
    await userEvent.click(await screen.findByRole('button', { name: 'Thème sombre' }))

    expect(document.documentElement).toHaveAttribute('data-theme', 'dark')
    expect(localStorage.getItem('novelrealm.admin.theme')).toBe('dark')
    expect(screen.getByRole('button', { name: 'Thème clair' })).toBeInTheDocument()
  })

  it('reads in English once asked to, and remembers it', async () => {
    const { unmount } = openShell()

    await userEvent.click(await screen.findByRole('button', { name: 'Switch to English' }))

    expect(document.documentElement).toHaveAttribute('lang', 'en')
    unmount()
    openShell()
    expect(await screen.findByRole('button', { name: 'Passer en français' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Novels' })).toBeInTheDocument()
  })

  it('reduces the menu to its icons from the button or the keyboard, and remembers it', async () => {
    const { unmount } = openShell()

    await userEvent.click(await screen.findByRole('button', { name: 'Fermer le menu' }))
    expect(screen.getByRole('button', { name: 'Ouvrir le menu' })).toHaveAttribute('aria-expanded', 'false')
    unmount()
    openShell()
    expect(await screen.findByRole('button', { name: 'Ouvrir le menu' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Romans' })).toBeInTheDocument()

    await userEvent.keyboard('{Control>}b{/Control}')
    expect(screen.getByRole('button', { name: 'Fermer le menu' })).toHaveAttribute('aria-expanded', 'true')
  })

  it('opens the menu over the page on a narrow screen, until a page is chosen', async () => {
    vi.stubGlobal('matchMedia', (query: string) => Object.assign(new EventTarget(), { matches: query === '(width <= 900px)' }))
    openShell()

    await userEvent.click(await screen.findByRole('button', { name: 'Ouvrir le menu' }))
    expect(screen.getByRole('button', { name: 'Fermer le menu', expanded: true })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('link', { name: 'Doublons' }))
    expect(screen.getByRole('button', { name: 'Ouvrir le menu' })).toBeInTheDocument()
  })

  it('signs out', async () => {
    const { fetchMock } = openShell()

    await userEvent.click(await screen.findByRole('button', { name: /lune/ }))
    await userEvent.click(screen.getByRole('menuitem', { name: 'Se déconnecter' }))

    expect(await screen.findByText('Connexion')).toBeInTheDocument()
    expect(fetchMock.mock.calls.map(([url]) => url)).toContainEqual(expect.stringMatching(/\/api\/auth\/logout$/))
  })

  it('gives the document its colours for as long as it shows', () => {
    const { unmount } = openShell()

    expect(document.documentElement).toHaveAttribute('data-space', 'admin')

    unmount()
    expect(document.documentElement).not.toHaveAttribute('data-space')
  })
})
