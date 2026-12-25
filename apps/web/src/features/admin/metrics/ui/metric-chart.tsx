import { i18n } from '@lingui/core'
import { msg, t } from '@lingui/core/macro'
import { ChartColumnIcon, ChartLineData01Icon } from '@hugeicons/core-free-icons'
import { useState } from 'react'
import { DayChart, type DayChartForm } from '@/components/chart/ui/day-chart'
import { Icon } from '@/components/icon/ui/icon'
import type { Period } from '@/features/admin/scope'
import type { MetricItem } from '../types/metric.types'

const FORMS = [
  { id: 'bars', label: msg`Bars`, icon: ChartColumnIcon },
  { id: 'lines', label: msg`Line`, icon: ChartLineData01Icon },
] as const

interface MetricChartProps {
  item: MetricItem
  period: Period
  height?: number | undefined
}

/** A figure day by day, in bars, or in a line over the same days of the period before. */
export function MetricChart({ item, period, height }: Readonly<MetricChartProps>) {
  const [form, setForm] = useState<DayChartForm>('bars')
  const { metric, legend, unit } = item
  const { days } = period

  return (
    <>
      <div className='flex min-h-[50px] items-center justify-between gap-4'>
        <div className='flex gap-[18px] text-muted-foreground'>
          <span className='flex items-center gap-[7px]'>
            <span aria-hidden='true' className='size-[9px] rounded-[2px] bg-series' />
            {legend}
          </span>
          {form === 'lines' && metric.previousDaily.length > 0 && (
            <span className='flex items-center gap-[7px]'>
              <span aria-hidden='true' className='h-0.5 w-[13px] bg-series-past' />
              {t`${days} days before`}
            </span>
          )}
        </div>
        <div role='group' aria-label={t`Shape of the chart`} className='inline-flex gap-0.5 rounded-md border p-0.5'>
          {FORMS.map(({ id, label, icon }) => (
            <button
              key={id}
              type='button'
              aria-label={i18n.t(label)}
              aria-pressed={form === id}
              onClick={() => {
                setForm(id)
              }}
              className='grid h-[25px] place-items-center rounded-[3px] px-[9px] text-muted-foreground hover:text-foreground aria-pressed:bg-accent aria-pressed:text-foreground max-[680px]:h-[34px]'
            >
              <Icon icon={icon} size={16} />
            </button>
          ))}
        </div>
      </div>
      <DayChart
        label={t`${legend}, over ${days} days`}
        from={period.from}
        values={metric.daily}
        previous={metric.previousDaily}
        trackedSince={metric.trackedSince}
        form={form}
        unit={unit}
        height={height}
      />
    </>
  )
}
