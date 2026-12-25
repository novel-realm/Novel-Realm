import type { ReactNode } from 'react'
import type { RegionRead } from '@/components/async-region/ui/async-region'
import { TablePager } from '@/components/data-table/ui/table-pager'
import { PageRegion } from './page-region'

interface PagedRegionProps<T extends { total: number }> {
  read: RegionRead<T> & { refetch: () => unknown }
  /** From 0. */
  page: number
  pageSize: number
  onPage: (page: number) => void
  children: (data: T) => ReactNode
}

/** A list the API gives one page at a time: the states of its read, and the pager under its table. */
export function PagedRegion<T extends { total: number }>({ read, page, pageSize, onPage, children }: Readonly<PagedRegionProps<T>>) {
  return (
    <PageRegion read={read}>
      {(data) => (
        <>
          {children(data)}
          {data.total > pageSize && <TablePager page={page} pageSize={pageSize} total={data.total} onPage={onPage} />}
        </>
      )}
    </PageRegion>
  )
}
