import { Moon02Icon, Sun03Icon } from '@hugeicons/core-free-icons'
import { t } from '@lingui/core/macro'
import { Icon } from '@/components/icon/ui/icon'
import { Tooltip } from '@/components/tooltip/ui/tooltip'
import { useTheme } from '@/features/admin/space'
import { HEADER_BUTTON } from '../constants/header.constants'

export function ThemeButton() {
  const { theme, switchTheme } = useTheme()
  const label = theme === 'dark' ? t`Light theme` : t`Dark theme`

  return (
    <Tooltip label={label} side='bottom'>
      <button type='button' aria-label={label} className={HEADER_BUTTON} onClick={switchTheme}>
        <Icon icon={theme === 'dark' ? Sun03Icon : Moon02Icon} size={17} />
      </button>
    </Tooltip>
  )
}
