import { useSyncExternalStore } from 'react'

/** Whether the screen answers a media query, followed as it changes. For what CSS cannot size, such as a drawing. */
export function useMediaQuery(query: string): boolean {
  const subscribe = (onChange: () => void) => {
    const list = window.matchMedia(query)

    list.addEventListener('change', onChange)

    return () => {
      list.removeEventListener('change', onChange)
    }
  }

  return useSyncExternalStore(subscribe, () => window.matchMedia(query).matches)
}
