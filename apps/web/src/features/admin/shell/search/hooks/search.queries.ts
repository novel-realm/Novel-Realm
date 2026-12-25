import { keepPreviousData } from '@tanstack/react-query'
import { readOptions } from '@/lib/api/api.query'

/** Under this, the API finds nothing. */
const SHORTEST = 2

/** The members and the novels whose name holds the words typed; the former answer stays while the next one comes. */
export function searchQuery(words: string) {
  return {
    ...readOptions('/api/admin/insight/search', { query: { q: words } }),
    enabled: words.length >= SHORTEST,
    placeholderData: keepPreviousData,
  }
}
