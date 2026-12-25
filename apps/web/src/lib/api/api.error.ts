import { z } from 'zod'

/** What an error without a message says. It stays out of the catalogs, which the public page does not load. */
const fallbackMessage = () => (document.documentElement.lang === 'fr' ? 'Erreur réseau' : 'Network error')

// ErrorResponse and ValidationErrorResponse of the contract, read leniently: a proxy or a crash may answer anything.
const errorBodySchema = z.object({
  message: z.string().optional(),
  code: z.string().optional(),
  errors: z.record(z.string(), z.string()).optional(),
})

/** A response of the API outside 2xx: its status, the message the API wrote for the user, and the invalid fields. */
export class ApiError extends Error {
  readonly status: number

  readonly fieldErrors: Readonly<Record<string, string>>

  readonly code: string | undefined

  constructor(status: number, message: string, fieldErrors: Readonly<Record<string, string>> = {}, code?: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.fieldErrors = fieldErrors
    this.code = code
  }
}

export function parseApiError(status: number, body: unknown): ApiError {
  const parsed = errorBodySchema.safeParse(body)

  if (!parsed.success) return new ApiError(status, fallbackMessage())

  return new ApiError(status, parsed.data.message ?? fallbackMessage(), parsed.data.errors ?? {}, parsed.data.code)
}
