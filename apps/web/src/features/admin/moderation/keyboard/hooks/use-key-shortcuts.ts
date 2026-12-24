import { useEffect } from 'react'

const WRITING = 'input, select, textarea, [contenteditable]'
const OVER_THE_PAGE = '[role=dialog], [role=menu]'
/** A phone shows the list or the case, and its keys say nothing of what is hidden. */
const PHONE = '(max-width: 680px)'

function isForSomethingElse(event: KeyboardEvent): boolean {
  if (event.ctrlKey || event.metaKey || event.altKey || event.repeat) return true

  const isWriting = event.target instanceof Element && event.target.closest(WRITING) !== null

  return isWriting || document.querySelector(OVER_THE_PAGE) !== null || window.matchMedia(PHONE).matches
}

/** Keys of one letter, which act wherever the focus is but in a field, a menu or a dialog. */
export function useKeyShortcuts(actions: Readonly<Record<string, () => void>>) {
  useEffect(() => {
    const listen = (event: KeyboardEvent) => {
      const act = actions[event.key.toLowerCase()]

      if (act === undefined || isForSomethingElse(event)) return

      event.preventDefault()
      act()
    }

    window.addEventListener('keydown', listen)

    return () => {
      window.removeEventListener('keydown', listen)
    }
  }, [actions])
}
