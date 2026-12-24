import '@testing-library/jest-dom/vitest'
import { notifyManager } from '@tanstack/react-query'
import { beforeEach, vi } from 'vitest'
import { activateLanguage } from '@/lib/i18n/i18n.service'
import { writeLanguage } from '@/lib/i18n/language.storage'

// React's act waits one setImmediate, and TanStack Query notifies through setTimeout(0): under load the timer comes
// second and a state read right after act is stale. A microtask always lands inside act.
notifyManager.setScheduler(queueMicrotask)

// Browser APIs jsdom lacks. They are stubbed before every test because the tests restore their own stubs with
// vi.unstubAllGlobals, which would remove these too.
function inertMediaQuery(query: string) {
  return {
    matches: false,
    media: query,
    onchange: null,
    addListener: vi.fn(),
    removeListener: vi.fn(),
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    dispatchEvent: vi.fn(() => true),
  }
}

class InertResizeObserver implements ResizeObserver {
  observe = vi.fn()
  unobserve = vi.fn()
  disconnect = vi.fn()
}

beforeEach(() => {
  // The tests read the admin space in French, so that each one also proves the translation of what it reads.
  writeLanguage('fr')
  activateLanguage('fr')
  vi.stubGlobal('matchMedia', inertMediaQuery)
  vi.stubGlobal('scrollTo', vi.fn())
  Element.prototype.scrollIntoView = vi.fn()
  vi.stubGlobal('ResizeObserver', InertResizeObserver)
})

// The menus of Radix ask for these on every element.
Object.assign(Element.prototype, { scrollIntoView: vi.fn(), hasPointerCapture: () => false, releasePointerCapture: vi.fn() })
