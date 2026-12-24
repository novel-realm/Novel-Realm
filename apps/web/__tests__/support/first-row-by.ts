import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'

/** Sorts the table on the page by a column, and gives the text of the first cell of its first row. */
export async function firstRowBy(column: string): Promise<string | null | undefined> {
  await userEvent.click(within(screen.getByRole('table')).getByRole('button', { name: column }))

  const first = screen.getAllByRole('row')[1]

  return first && within(first).getAllByRole('cell')[0]?.textContent
}
