import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import { ReviewTable } from '@/features/admin/novels/readers/ui/review-table'
import type { NovelReviewResponse } from '@/lib/api/schema'

const severe: NovelReviewResponse = {
  reviewId: 1,
  memberId: 7,
  pseudo: 'Embercrow',
  rating: 2,
  body: 'Un début lent.',
  chapter: 4,
  spoiler: false,
  writtenAt: '2026-12-20T09:00:00Z',
}

const happy: NovelReviewResponse = { ...severe, reviewId: 2, memberId: 8, pseudo: 'Arcadia', rating: 5, chapter: 1230 }

const authors = () => screen.getAllByRole('link').map(({ textContent }) => textContent)

describe('ReviewTable', () => {
  it.each(['Note', 'Lu jusqu’au'])('sorts by « %s », and turns the order round', async (column) => {
    render(<ReviewTable reviews={[severe, happy]} />, { wrapper: MemoryRouter })

    const name = screen.getByRole('button', { name: column })

    await userEvent.click(name)
    expect(authors()).toEqual(['Arcadia', 'Embercrow'])

    await userEvent.click(name)
    expect(authors()).toEqual(['Embercrow', 'Arcadia'])
  })

  it('says that nobody wrote a review', () => {
    render(<ReviewTable reviews={[]} />)

    expect(screen.getByText(/avis/i)).toBeInTheDocument()
  })
})
