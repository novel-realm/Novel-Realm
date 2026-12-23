import { InvariantError } from '@/lib/errors/invariant-error'
import type { Language } from '../../language/types/language.types'
import type { CaptureName } from '../types/capture.types'

const FILES = import.meta.glob<string>('/src/assets/landing/*.webp', { eager: true, query: '?url', import: 'default' })

function addressOf(file: string): string {
  const address = FILES[`/src/assets/landing/${file}.webp`]

  if (address === undefined) throw new InvariantError(`src/assets/landing/ holds no ${file}.webp`)

  return address
}

/** The addresses of one capture in a language, for a light and a dark device. */
export function captureAddresses(name: CaptureName, language: Language) {
  return { light: addressOf(`${name}-${language}-light`), dark: addressOf(`${name}-${language}-dark`) }
}
