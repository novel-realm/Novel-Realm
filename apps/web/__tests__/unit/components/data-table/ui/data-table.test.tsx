import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import type { Column } from '@/components/data-table/types/data-table.types'
import { DataTable } from '@/components/data-table/ui/data-table'
import { renderWithClient } from '../../../../support/render-with-client'

interface Novel {
  id: number
  title: string
  rating: number | null
}

const COLUMNS: readonly Column<Novel>[] = [
  { id: 'title', label: 'Roman', cell: (row) => row.title, sortBy: (row) => row.title },
  { id: 'rating', label: 'Note', align: 'end', cell: (row) => row.rating ?? '—', sortBy: (row) => row.rating },
]

const NOVELS: readonly Novel[] = [
  { id: 1, title: 'Élan', rating: 3 },
  { id: 2, title: 'Zénith', rating: null },
  { id: 3, title: 'Abysse', rating: 5 },
]

function table(rows: readonly Novel[], isExcerpt = false) {
  return (
    <DataTable
      label='Romans'
      rows={rows}
      rowKey={(row) => row.id}
      columns={COLUMNS}
      empty='Aucun roman.'
      pageSize={2}
      rowHref={(row) => (row.rating === null ? null : `/romans/${String(row.id)}`)}
      isExcerpt={isExcerpt}
    />
  )
}

const shownTitles = () =>
  screen
    .getAllByRole('row')
    .slice(1)
    .map((row) => within(row).getAllByRole('cell')[0]?.textContent)

describe('DataTable', () => {
  it('sorts numbers from the greatest, keeps what has no value last, and turns the order round', async () => {
    renderWithClient(table(NOVELS))

    await userEvent.click(screen.getByRole('button', { name: 'Note' }))
    expect(shownTitles()).toEqual(['Abysse', 'Élan'])
    expect(screen.getByRole('columnheader', { name: /Note/ })).toHaveAttribute('aria-sort', 'descending')

    await userEvent.click(screen.getByRole('button', { name: /Note/ }))
    expect(shownTitles()).toEqual(['Élan', 'Abysse'])
  })

  it('sorts words the French way', async () => {
    renderWithClient(table(NOVELS))
    await userEvent.click(screen.getByRole('button', { name: 'Roman' }))

    expect(shownTitles()).toEqual(['Abysse', 'Élan'])
  })

  it('goes from page to page, and back to the first when the order changes', async () => {
    renderWithClient(table(NOVELS))
    await userEvent.click(screen.getByRole('button', { name: 'Page suivante' }))

    expect(shownTitles()).toEqual(['Abysse'])
    expect(screen.getByText('3 à 3 sur 3')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Page suivante' })).toBeDisabled()

    await userEvent.click(screen.getByRole('button', { name: 'Roman' }))
    expect(screen.getByText('1 à 2 sur 3')).toBeInTheDocument()
  })

  it('stays on a page that exists when a filter leaves fewer rows', async () => {
    const { rerender } = renderWithClient(table(NOVELS))

    await userEvent.click(screen.getByRole('button', { name: 'Page suivante' }))
    rerender(table(NOVELS.slice(0, 1)))

    expect(shownTitles()).toEqual(['Élan'])
  })

  it('leads from a row to its page, when it has one', () => {
    renderWithClient(table(NOVELS))

    expect(screen.getByRole('link', { name: 'Élan' })).toHaveAttribute('href', '/romans/1')
    expect(screen.queryByRole('link', { name: 'Zénith' })).not.toBeInTheDocument()
  })

  it('shows the first rows alone in an excerpt', () => {
    renderWithClient(table(NOVELS, true))

    expect(shownTitles()).toHaveLength(2)
    expect(screen.queryByRole('button', { name: 'Page suivante' })).not.toBeInTheDocument()
  })

  it('says why it is empty', () => {
    renderWithClient(table([]))

    expect(screen.getByText('Aucun roman.')).toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
  })
})
