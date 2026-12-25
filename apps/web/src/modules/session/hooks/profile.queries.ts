import { readOptions } from '@/lib/api/api.query'

/** The profile of the member who is signed in; a 401 when nobody is. */
export const ownProfileQuery = readOptions('/api/users/me')
