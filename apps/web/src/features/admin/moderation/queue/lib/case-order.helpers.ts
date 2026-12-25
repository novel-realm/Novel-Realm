import type { ModerationCaseResponse } from '@/lib/api/schema'

/** The case after this one, or before it, round the ends of the list; null when no other waits. */
export function neighbourOf(cases: readonly ModerationCaseResponse[], id: number, step: 1 | -1): number | null {
  const others = cases.filter((waiting) => waiting.id !== id)
  // Without this case, the one that followed it stands at its place. A case that left the list counts as before the first.
  const place = Math.max(
    0,
    cases.findIndex((waiting) => waiting.id === id),
  )
  const next = step === 1 ? (others[place] ?? others[0]) : others.at(place - 1)

  return next?.id ?? null
}
