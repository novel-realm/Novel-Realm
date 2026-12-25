import { act, renderHook } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { useMediaQuery } from '@/hooks/use-media-query'

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('useMediaQuery', () => {
  it('follows the screen as it changes', () => {
    const list = Object.assign(new EventTarget(), { matches: false })

    vi.stubGlobal('matchMedia', () => list)
    const { result } = renderHook(() => useMediaQuery('(width < 680px)'))

    expect(result.current).toBe(false)

    act(() => {
      list.matches = true
      list.dispatchEvent(new Event('change'))
    })

    expect(result.current).toBe(true)
  })
})
