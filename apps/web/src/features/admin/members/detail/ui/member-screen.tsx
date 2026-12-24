import { useIdParam } from '@/features/admin/frame'
import { MemberPage } from './member-page'
import { MissingMember } from './missing-member'

/** The member of the address. Another one is another page: nothing of the former stays on it. */
export function MemberScreen() {
  const id = useIdParam()

  return id === null ? <MissingMember /> : <MemberPage key={id} id={id} />
}
