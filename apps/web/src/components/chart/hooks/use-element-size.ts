import { useLayoutEffect, useRef, useState } from 'react'

/** Used until the element is measured, and where nothing has a size, as in a test. */
const UNMEASURED = 720

/** The width and the height of an element, followed as they change; its height is 0 until it is measured. */
export function useElementSize<E extends HTMLElement>() {
  const ref = useRef<E>(null)
  const [width, setWidth] = useState(UNMEASURED)
  const [height, setHeight] = useState(0)

  useLayoutEffect(() => {
    const element = ref.current

    if (element === null) return undefined

    const measure = () => {
      if (element.clientWidth === 0) return

      setWidth(element.clientWidth)
      setHeight(element.clientHeight)
    }

    measure()
    const observer = new ResizeObserver(measure)

    observer.observe(element)

    return () => {
      observer.disconnect()
    }
  }, [])

  return { ref, width, height }
}
