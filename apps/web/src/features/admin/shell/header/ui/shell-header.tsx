import { Search01Icon, SidebarLeftIcon } from '@hugeicons/core-free-icons'
import { t } from '@lingui/core/macro'
import { Link } from 'react-router'
import { Icon } from '@/components/icon/ui/icon'
import { LogoIcon } from '@/components/logo/ui/logo'
import { Tooltip } from '@/components/tooltip/ui/tooltip'
import { paths } from '@/lib/routing/paths.constants'
import { AccountMenu } from '../../account/ui/account-menu'
import { HEADER_BUTTON } from '../constants/header.constants'
import { LanguageButton } from './language-button'
import { ThemeButton } from './theme-button'

interface ShellHeaderProps {
  /** Whether the rail shows its words, or covers the page on a narrow screen. */
  isRailWhole: boolean
  onRail: () => void
  onSearch: () => void
}

/** The one bar over every page: the rail, the search over the whole space, and the settings of who is signed in. */
export function ShellHeader({ isRailWhole, onRail, onSearch }: Readonly<ShellHeaderProps>) {
  const railLabel = isRailWhole ? t`Close the menu` : t`Open the menu`

  return (
    <header className='col-span-full grid grid-cols-[1fr_minmax(0,440px)_1fr] items-center gap-3 border-b bg-sidebar px-3 max-[680px]:grid-cols-[1fr_auto_auto] max-[680px]:gap-0.5 max-[680px]:px-2'>
      <div className='flex min-w-0 items-center gap-1.5'>
        <Tooltip label={`${railLabel} (Ctrl B)`} side='bottom'>
          <button type='button' aria-label={railLabel} aria-expanded={isRailWhole} className={HEADER_BUTTON} onClick={onRail}>
            <Icon icon={SidebarLeftIcon} size={18} />
          </button>
        </Tooltip>
        <Link to={paths.admin.overview} className='flex min-w-0 items-center gap-2 px-1 text-[15px] font-[650] tracking-[-0.03em]'>
          <LogoIcon className='size-5 shrink-0' />
          <span className='truncate'>Novel Realm</span>
        </Link>
      </div>
      <button
        type='button'
        onClick={onSearch}
        className='flex h-[33px] items-center gap-2.5 rounded-md border bg-background px-[11px] text-muted-foreground hover:border-muted-foreground hover:text-foreground max-[680px]:size-10 max-[680px]:justify-center max-[680px]:border-0 max-[680px]:bg-transparent max-[680px]:p-0'
      >
        <Icon icon={Search01Icon} size={16} />
        <span className='truncate max-[680px]:sr-only'>{t`Search a member, a novel, a page`}</span>
        <kbd className='ml-auto shrink-0 font-sans text-xs opacity-75 max-[900px]:hidden'>Ctrl K</kbd>
      </button>
      <div className='flex min-w-0 items-center justify-end gap-0.5'>
        <LanguageButton />
        <ThemeButton />
        <AccountMenu />
      </div>
    </header>
  )
}
