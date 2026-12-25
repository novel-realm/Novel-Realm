import { t } from '@lingui/core/macro'
import { SelectMenu } from '@/components/select-menu/ui/select-menu'
import { groupOptions, periodOptions } from '../lib/scope-options.helpers'
import { useScope } from '../hooks/use-scope'

export function PeriodFilter() {
  const { days, setDays } = useScope()

  return <SelectMenu label={t`Period`} value={days} options={periodOptions()} onChange={setDays} />
}

export function GroupFilter() {
  const { group, setGroup } = useScope()

  return <SelectMenu label={t`Members counted`} value={group} options={groupOptions()} onChange={setGroup} />
}
