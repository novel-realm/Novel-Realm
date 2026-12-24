import { i18n } from '@lingui/core'
import { t } from '@lingui/core/macro'
import type { ApiResponse } from '@/lib/api/api.call'
import { paths } from '@/lib/routing/paths.constants'
import { SECTIONS } from '../../navigation/constants/navigation.constants'

type Found = ApiResponse<'/api/admin/insight/search', 'get'>

export interface SearchResult {
  to: string
  label: string
  /** What the result is: a page, a member, or the author of a novel. */
  kind: string
}

/** The pages first, then the members and the novels the API found. */
export function searchResults(words: string, found: Found | undefined): SearchResult[] {
  const pages = SECTIONS.flatMap((section) => section.destinations)
    .map(({ to, label }) => ({ to, label: i18n.t(label), kind: t`Page` }))
    .filter(({ label }) => label.toLowerCase().includes(words.toLowerCase()))

  if (words === '' || found === undefined) return pages

  return [
    ...pages,
    ...found.members.map(({ id, pseudo }) => ({ to: paths.admin.member(id), label: pseudo, kind: t`Member` })),
    ...found.novels.map(({ id, title, author }) => ({ to: paths.admin.novel(id), label: title, kind: author })),
  ]
}
