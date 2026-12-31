import type { Passage, PassagePart } from '../types/privacy.types'

export function wordsOf(part: PassagePart): string {
  if (typeof part === 'string') return part

  return 'strong' in part ? part.strong : part.text
}

export function textOf(passage: Passage): string {
  return passage.map(wordsOf).join('')
}
