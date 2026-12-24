import { t } from '@lingui/core/macro'
import { ArrowLeft01Icon, ArrowRight01Icon } from '@hugeicons/core-free-icons'
import { Icon } from '@/components/icon/ui/icon'
import { Button } from '@/components/primitives/button'
import { formatCount } from '@/lib/format/numbers.formatters'

interface TablePagerProps {
  /** From 0. */
  page: number
  pageSize: number
  total: number
  onPage: (page: number) => void
}

/** Which rows show, out of how many, and the way to the others. */
export function TablePager({ page, pageSize, total, onPage }: Readonly<TablePagerProps>) {
  const pages = Math.ceil(total / pageSize)
  const first = page * pageSize + 1
  const last = Math.min(total, (page + 1) * pageSize)

  const from = formatCount(first)
  const to = formatCount(last)
  const all = formatCount(total)
  const rank = page + 1

  return (
    <div className='flex items-center gap-2 pt-3 text-muted-foreground'>
      <span>{t`${from} to ${to} of ${all}`}</span>
      <span className='mr-1 ml-auto max-[680px]:hidden'>{t`Page ${rank} of ${pages}`}</span>
      <Button
        variant='outline'
        size='icon-sm'
        aria-label={t`Previous page`}
        className='max-[680px]:ml-auto max-[680px]:size-10'
        disabled={page === 0}
        onClick={() => {
          onPage(page - 1)
        }}
      >
        <Icon icon={ArrowLeft01Icon} />
      </Button>
      <Button
        variant='outline'
        size='icon-sm'
        aria-label={t`Next page`}
        className='max-[680px]:size-10'
        disabled={page >= pages - 1}
        onClick={() => {
          onPage(page + 1)
        }}
      >
        <Icon icon={ArrowRight01Icon} />
      </Button>
    </div>
  )
}
