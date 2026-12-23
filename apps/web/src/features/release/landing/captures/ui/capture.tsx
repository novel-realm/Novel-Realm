import { useLanguage } from '../../language/hooks/use-language'
import { CAPTURE_ALTS } from '../constants/captures.constants'
import { captureAddresses } from '../lib/capture-files.helpers'
import type { CaptureName } from '../types/capture.types'

const SCREEN = { width: 810, height: 1800 }

interface CaptureProps {
  name: CaptureName
  size?: { width: number; height: number }
  /** Eager for a capture the page opens on; the others wait until they come near the window. */
  loading?: 'eager' | 'lazy'
}

/** A capture of the app in the language of the page and the theme of the device. */
export function Capture({ name, size = SCREEN, loading = 'lazy' }: Readonly<CaptureProps>) {
  const { language } = useLanguage()
  const { light, dark } = captureAddresses(name, language)

  return (
    <picture>
      <source srcSet={dark} media='(prefers-color-scheme: dark)' />
      <img src={light} alt={CAPTURE_ALTS[name][language]} {...size} loading={loading} className='h-auto w-full' />
    </picture>
  )
}
