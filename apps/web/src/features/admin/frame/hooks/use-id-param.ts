import { useParams } from 'react-router'
import { z } from 'zod'

const idSchema = z.coerce.number().int().positive()

/** The number at the end of the address, or null when it holds something else. */
export function useIdParam(): number | null {
  return idSchema.safeParse(useParams().id).data ?? null
}
