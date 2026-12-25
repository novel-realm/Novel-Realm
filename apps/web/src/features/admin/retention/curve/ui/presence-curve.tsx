import { plural, t } from '@lingui/core/macro'
import { SectionHeading } from '@/components/section-heading/ui/section-heading'
import { ShareCurve } from '@/components/share-curve/ui/share-curve'

/** Under a week, the line would say less than the table of the weeks. */
const DAYS_OF_A_WEEK = 7

const nameDay = (day: number) => (day === 0 ? t`Sign-up` : t`${plural(day, { one: '# day', other: '# days' })} after sign-up`)

export function PresenceCurve({ shares }: Readonly<{ shares: readonly number[] }>) {
  return (
    <>
      <SectionHeading title={t`Share of sign-ups still here`} />
      {shares.length > DAYS_OF_A_WEEK ? (
        <ShareCurve label={t`Share of members still here, by day after sign-up`} shares={shares} nameDay={nameDay} />
      ) : (
        <p className='py-[34px] text-muted-foreground'>{t`The curve starts after one week. The first days are in the table.`}</p>
      )}
    </>
  )
}
