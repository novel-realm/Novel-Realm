import { useState } from 'react'
import { useMediaQuery } from '@/hooks/use-media-query'
import { readRailForm, writeRailForm } from '../state/rail.storage'

/** The rail stands beside the page, whole or reduced to its icons; on a narrow screen, it opens over it. */
export function useRail() {
  const isNarrow = useMediaQuery('(width <= 900px)')
  const [form, setForm] = useState(readRailForm)
  const [isOpen, setOpen] = useState(false)

  const toggle = () => {
    if (isNarrow) {
      setOpen(!isOpen)

      return
    }

    const next = form === 'whole' ? 'icons' : 'whole'

    writeRailForm(next)
    setForm(next)
  }

  const close = () => {
    setOpen(false)
  }

  return { isCollapsed: form === 'icons' && !isNarrow, isOpen, isWhole: isNarrow ? isOpen : form === 'whole', toggle, close }
}
