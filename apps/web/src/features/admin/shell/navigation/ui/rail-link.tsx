import { i18n } from '@lingui/core'
import { t } from '@lingui/core/macro'
import { NavLink } from 'react-router'
import { Icon } from '@/components/icon/ui/icon'
import { Tooltip } from '@/components/tooltip/ui/tooltip'
import { formatCount } from '@/lib/format/numbers.formatters'
import { paths } from '@/lib/routing/paths.constants'
import { cn } from '@/lib/styling/class-names'
import type { Destination } from '../constants/navigation.constants'

interface RailLinkProps {
  destination: Destination
  /** What waits there. It shows once there is something, without a colour of its own. */
  waiting?: number | undefined
  /** The icon alone, whose name shows under the pointer. */
  isCollapsed: boolean
  onNavigate: () => void
}

export function RailLink({ destination, waiting = 0, isCollapsed, onNavigate }: Readonly<RailLinkProps>) {
  const label = i18n.t(destination.label)

  const link = (
    <NavLink
      to={destination.to}
      end={destination.to === paths.admin.overview}
      onClick={onNavigate}
      className={cn(
        'relative my-px flex h-[33px] shrink-0 items-center gap-[11px] rounded-md px-2.5 text-muted-foreground hover:text-foreground',
        'aria-[current=page]:bg-accent aria-[current=page]:font-medium aria-[current=page]:text-foreground max-[900px]:h-[42px]',
        waiting > 0 && 'text-foreground',
      )}
    >
      <Icon icon={destination.icon} size={16} />
      <span className={cn(isCollapsed && 'sr-only')}>{label}</span>
      {waiting > 0 && (
        <span className={cn('text-xs font-medium text-muted-foreground', isCollapsed ? 'absolute top-0 right-1 text-[11px]' : 'ml-auto')}>
          {formatCount(waiting)}
          <span className='sr-only'> {t`to review`}</span>
        </span>
      )}
    </NavLink>
  )

  if (!isCollapsed) return link

  return (
    <Tooltip label={label} side='right'>
      {link}
    </Tooltip>
  )
}
