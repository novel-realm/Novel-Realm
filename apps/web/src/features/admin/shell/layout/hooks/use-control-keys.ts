import { useEffect, useEffectEvent } from 'react'

/** What Ctrl, or Cmd on a Mac, does with a letter, wherever the focus is. */
export function useControlKeys(actions: Readonly<Record<string, () => void>>) {
  const run = useEffectEvent((event: KeyboardEvent) => {
    const action = event.ctrlKey || event.metaKey ? actions[event.key.toLowerCase()] : undefined

    if (action === undefined) return

    event.preventDefault()
    action()
  })

  useEffect(() => {
    window.addEventListener('keydown', run)

    return () => {
      window.removeEventListener('keydown', run)
    }
  }, [])
}
