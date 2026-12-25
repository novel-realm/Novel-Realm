import { msg } from '@lingui/core/macro'
import { paths } from '@/lib/routing/paths.constants'

/** The tables of the first page, and the page that says more of each. */
export const RANKINGS = [
  { id: 'novels', label: msg`Novels`, more: { to: paths.admin.novels, label: msg`All novels` } },
  { id: 'sources', label: msg`Sources`, more: { to: paths.admin.sources, label: msg`Sources` } },
  { id: 'chapters', label: msg`Commented chapters`, more: { to: paths.admin.discussions, label: msg`Discussions` } },
  { id: 'members', label: msg`Members`, more: { to: paths.admin.members, label: msg`All members` } },
  { id: 'languages', label: msg`Languages`, more: null },
] as const
