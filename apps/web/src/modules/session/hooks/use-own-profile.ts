import { useQuery } from '@tanstack/react-query'
import { ownProfileQuery } from './profile.queries'

/** The profile of the member who is signed in, once `AdminGate` has let them in. */
export function useOwnProfile() {
  return useQuery(ownProfileQuery).data
}
