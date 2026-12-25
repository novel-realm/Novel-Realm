import { readOptions } from '@/lib/api/api.query'

/** The cases that wait, oldest first. A small team never has more open at once than one page holds. */
export const openCasesQuery = readOptions('/api/admin/moderation/cases', { query: { limit: 50 } })

/** One case with what a decision needs. The API refuses it once somebody has settled it. */
export function caseQuery(id: number) {
  return readOptions('/api/admin/moderation/cases/{id}', { path: { id } })
}
