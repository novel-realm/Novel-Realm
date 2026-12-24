import { ApiError } from '@/lib/api/api.error'

/** Whether the API refuses a case because somebody has already settled it. */
export function isAlreadySettled(error: Error | null): error is ApiError {
  return error instanceof ApiError && error.code === 'CASE_NOT_OPEN'
}
