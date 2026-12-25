import { t } from '@lingui/core/macro'
import { call, type ApiResponse } from '@/lib/api/api.call'

export type OwnProfile = ApiResponse<'/api/users/me', 'get'>

/** The account is right and its password too, but it is not one of an administrator. */
class NotAdministratorError extends Error {
  constructor() {
    super(t`This account has no access to the administration.`)
    this.name = 'NotAdministratorError'
  }
}

interface Credentials {
  email: string
  password: string
}

/** Signs an administrator in; any other account is signed out again at once. */
export async function openAdminSession(credentials: Credentials): Promise<OwnProfile> {
  await call('post', '/api/auth/login', { body: credentials })
  const profile = await call('get', '/api/users/me')

  if (profile.admin) return profile

  await call('post', '/api/auth/logout')

  throw new NotAdministratorError()
}
