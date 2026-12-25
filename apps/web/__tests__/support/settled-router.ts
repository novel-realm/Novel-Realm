import type { createMemoryRouter } from 'react-router'

/**
 * Resolves once the router has loaded its first location and no navigation is pending. The first location imports
 * its lazy page modules, which a busy full suite can take more than a second to transform: the router says when it is
 * done, where a poll would give up at its own timeout.
 */
export function settled(router: ReturnType<typeof createMemoryRouter>) {
  const isSettled = (state: typeof router.state) => state.initialized && state.navigation.state === 'idle'

  return new Promise<void>((resolve) => {
    if (isSettled(router.state)) {
      resolve()

      return
    }

    const unsubscribe = router.subscribe((state) => {
      if (isSettled(state)) {
        unsubscribe()
        resolve()
      }
    })
  })
}
