import { i18n } from '@lingui/core'
import { plural } from '@lingui/core/macro'
import { useEffect, useRef } from 'react'
import { REASON_LABELS } from '@/features/admin/actions'
import type { ModerationCaseResponse } from '@/lib/api/schema'
import { cn } from '@/lib/styling/class-names'
import { KIND_LABELS } from '../../casefile/constants/case-labels.constants'
import { formatWaiting } from '../lib/waiting.formatters'

interface CaseItemProps {
  waiting: ModerationCaseResponse
  isOpen: boolean
  onOpen: () => void
}

function CaseItem({ waiting, isOpen, onOpen }: Readonly<CaseItemProps>) {
  const button = useRef<HTMLButtonElement>(null)
  const { reports } = waiting

  // The keys J and K may reach a case out of sight.
  useEffect(() => {
    if (isOpen) button.current?.scrollIntoView({ block: 'nearest' })
  }, [isOpen])

  return (
    <button
      ref={button}
      type='button'
      aria-current={isOpen}
      onClick={onOpen}
      className='block w-full border-b px-edge pt-3 pb-[13px] text-start hover:bg-muted aria-[current=true]:bg-accent aria-[current=true]:shadow-[inset_2px_0_var(--primary)] min-[681px]:pr-[18px]'
    >
      <span className='flex justify-between gap-2.5'>
        <b className='font-semibold'>{i18n.t(REASON_LABELS[waiting.reason])}</b>
        <span className='shrink-0 text-muted-foreground'>{formatWaiting(waiting.reportedAt)}</span>
      </span>
      <span className={cn('my-[3px] line-clamp-2 wrap-anywhere', waiting.excerpt === null && 'text-muted-foreground')}>
        {waiting.excerpt ?? i18n.t(KIND_LABELS[waiting.kind])}
      </span>
      <span className='flex justify-between gap-2.5 text-muted-foreground'>
        <span className='truncate'>{waiting.pseudo}</span>
        <span className='shrink-0'>{plural(reports, { one: '# report', other: '# reports' })}</span>
      </span>
    </button>
  )
}

interface CaseListProps {
  cases: readonly ModerationCaseResponse[]
  openId: number
  onOpen: (id: number) => void
}

/** The cases that wait, the oldest first. */
export function CaseList({ cases, openId, onOpen }: Readonly<CaseListProps>) {
  return (
    <ul>
      {cases.map((waiting) => (
        <li key={waiting.id}>
          <CaseItem
            waiting={waiting}
            isOpen={waiting.id === openId}
            onOpen={() => {
              onOpen(waiting.id)
            }}
          />
        </li>
      ))}
    </ul>
  )
}
