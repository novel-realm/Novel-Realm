import { useLayoutEffect, useRef, useState } from 'react'
import { fittingRows } from '../lib/pages.helpers'

/** Where nothing has a size, as in a test. */
const UNMEASURED = 20

function measureRows(list: HTMLElement, page: HTMLElement | null): number {
  if (page === null || page.clientHeight === 0) return UNMEASURED

  const above = list.getBoundingClientRect().top - page.getBoundingClientRect().top + page.scrollTop

  return fittingRows({ above, height: page.clientHeight, isPhone: window.matchMedia('(width <= 680px)').matches })
}

/** The rows that fill the screen from where a list starts, followed as the screen or what stands above changes; null until measured. */
export function useFittingRows() {
  const ref = useRef<HTMLDivElement>(null)
  const [rows, setRows] = useState<number | null>(null)

  useLayoutEffect(() => {
    const list = ref.current

    if (list === null) return undefined

    const page = list.closest('main')

    const measure = () => {
      setRows(measureRows(list, page))
    }

    measure()
    const observer = new ResizeObserver(measure)

    for (const element of [page, page?.firstElementChild]) if (element) observer.observe(element)

    return () => {
      observer.disconnect()
    }
  }, [])

  return { ref, rows }
}
