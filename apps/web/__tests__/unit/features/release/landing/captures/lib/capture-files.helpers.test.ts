import { expect, it } from 'vitest'
import { captureAddresses } from '@/features/release/landing/captures/lib/capture-files.helpers'
import type { CaptureName } from '@/features/release/landing/captures/types/capture.types'

const NAMES: CaptureName[] = ['library', 'passage', 'comments', 'feed', 'thread']

it.each(NAMES)('finds the file of the capture %s in both languages and both themes', (name) => {
  for (const language of ['fr', 'en'] as const) {
    const { light, dark } = captureAddresses(name, language)

    expect(light).toContain(`${name}-${language}-light`)
    expect(dark).toContain(`${name}-${language}-dark`)
  }
})
