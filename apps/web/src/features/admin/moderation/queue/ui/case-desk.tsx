import { useQuery } from '@tanstack/react-query'
import { t } from '@lingui/core/macro'
import { useEffect, useRef, useState } from 'react'
import { PageRegion } from '@/features/admin/frame'
import type { ModerationCaseResponse } from '@/lib/api/schema'
import { cn } from '@/lib/styling/class-names'
import { CaseView } from '../../casefile/ui/case-view'
import { useDecideCase } from '../../decision/hooks/decision.mutations'
import { DecisionPanel } from '../../decision/ui/decision-panel'
import { useKeyShortcuts } from '../../keyboard/hooks/use-key-shortcuts'
import { caseQuery } from '../hooks/cases.queries'
import { neighbourOf } from '../lib/case-order.helpers'
import { isAlreadySettled } from '../lib/refusal.helpers'
import { CaseList } from './case-list'
import { SettledCase } from './settled-case'

const GRID =
  'grid h-full grid-cols-[clamp(270px,22vw,360px)_minmax(0,1fr)_clamp(290px,23vw,380px)] grid-rows-[minmax(0,1fr)] max-[1180px]:h-auto max-[1180px]:min-h-full max-[1180px]:grid-cols-[270px_minmax(0,1fr)] max-[1180px]:grid-rows-[auto_1fr] max-[680px]:block'
const PART = 'min-w-0 overflow-y-auto max-[1180px]:overflow-visible'
const LIST = 'max-[1180px]:row-span-2'
const CASE = 'border-l px-[26px] pt-[18px] pb-10 max-[680px]:border-l-0 max-[680px]:px-edge max-[680px]:pt-3.5 max-[680px]:pb-5'
const DECISION =
  'border-l px-edge pt-3.5 pb-10 min-[681px]:pl-[22px] max-[1180px]:border-t max-[1180px]:min-[681px]:pl-[26px] max-[680px]:border-l-0'

interface CaseDeskProps {
  /** The cases that wait; `first` is the oldest of them. */
  cases: readonly ModerationCaseResponse[]
  first: ModerationCaseResponse
}

/** The list, the case and the decision side by side; on a phone, the list then the case. */
export function CaseDesk({ cases, first }: Readonly<CaseDeskProps>) {
  const desk = useRef<HTMLDivElement>(null)
  // Null until a case is chosen: a wide screen shows the first one beside the list, a phone the list alone.
  const [chosen, setChosen] = useState<number | null>(null)
  const openId = chosen ?? first.id
  const read = useQuery(caseQuery(openId))
  const { decide, isPending } = useDecideCase((id) => {
    setChosen(neighbourOf(cases, id, 1))
  })

  const step = (direction: 1 | -1) => {
    setChosen(neighbourOf(cases, openId, direction) ?? openId)
  }

  useKeyShortcuts({
    j: () => {
      step(1)
    },
    k: () => {
      step(-1)
    },
  })

  // Under a wide screen the page scrolls as one: another case, or the list again, starts from its top.
  useEffect(() => {
    desk.current?.scrollIntoView({ block: 'start' })
  }, [chosen])

  const refusal = read.data === undefined && isAlreadySettled(read.error) ? read.error.message : null
  const hiddenOnPhone = chosen === null ? 'max-[680px]:hidden' : ''

  return (
    <div ref={desk} className={GRID}>
      <nav aria-label={t`Cases to review`} className={cn(PART, LIST, chosen !== null && 'max-[680px]:hidden')}>
        <CaseList cases={cases} openId={openId} onOpen={setChosen} />
      </nav>
      <section key={`case-${String(openId)}`} aria-label={t`Case`} className={cn(PART, CASE, hiddenOnPhone)}>
        <button
          type='button'
          onClick={() => {
            setChosen(null)
          }}
          className='mb-1 hidden min-h-10 font-medium text-primary max-[680px]:block'
        >
          {t`Back to the list`}
        </button>
        {refusal === null ? (
          <PageRegion read={read}>{(open) => <CaseView open={open} />}</PageRegion>
        ) : (
          <SettledCase
            message={refusal}
            onLeave={() => {
              setChosen(neighbourOf(cases, openId, 1))
            }}
          />
        )}
      </section>
      {read.data !== undefined && (
        <section key={`decision-${String(openId)}`} aria-label={t`Decision`} className={cn(PART, DECISION, hiddenOnPhone)}>
          <DecisionPanel
            open={read.data}
            isPending={isPending}
            onDecide={(decision) => {
              decide({ id: openId, decision })
            }}
          />
        </section>
      )}
    </div>
  )
}
