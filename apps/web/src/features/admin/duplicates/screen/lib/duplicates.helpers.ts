import type { DuplicatedNovelResponse, DuplicatedWorkResponse } from '@/lib/api/schema'

const sum = (values: readonly number[]) => values.reduce((total, value) => total + value, 0)

const isDiscussed = ({ comments, reviews }: DuplicatedWorkResponse) => comments + reviews > 0

/** What the sheets of a novel hold together. */
export function totalOf({ works }: DuplicatedNovelResponse, figure: 'comments' | 'reviews'): number {
  return sum(works.map((sheet) => sheet[figure]))
}

/** The readers of the sheets that do not show the discussion, held by the first one; none while nobody wrote. */
export function readersApart({ works }: DuplicatedNovelResponse): number {
  return works.some(isDiscussed) ? sum(works.slice(1).map(({ readers }) => readers)) : 0
}

export function duplicateTotals(novels: readonly DuplicatedNovelResponse[]) {
  return {
    novels: novels.length,
    extraSheets: sum(novels.map(({ works }) => works.length - 1)),
    readersApart: sum(novels.map(readersApart)),
    written: sum(novels.map((novel) => totalOf(novel, 'comments') + totalOf(novel, 'reviews'))),
  }
}
