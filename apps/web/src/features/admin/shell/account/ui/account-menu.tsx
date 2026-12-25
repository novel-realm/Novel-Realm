import { ArrowDown01Icon, UserCircleIcon } from '@hugeicons/core-free-icons'
import { t } from '@lingui/core/macro'
import { DropdownMenu } from 'radix-ui'
import { Icon } from '@/components/icon/ui/icon'
import { useOwnProfile, useSignOut } from '@/modules/session'

/** Who is signed in, and the way out. */
export function AccountMenu() {
  const profile = useOwnProfile()
  const signOut = useSignOut()

  return (
    <DropdownMenu.Root modal={false}>
      <DropdownMenu.Trigger className='flex h-[33px] min-w-0 items-center gap-1.5 rounded-md px-2 font-medium text-muted-foreground hover:bg-accent hover:text-foreground max-[900px]:h-10'>
        <span className='sr-only'>{t`Account`}</span>
        <Icon icon={UserCircleIcon} size={18} className='min-[681px]:hidden' />
        <span className='truncate max-[680px]:sr-only'>{profile?.pseudo ?? ''}</span>
        <Icon icon={ArrowDown01Icon} size={15} className='max-[680px]:hidden' />
      </DropdownMenu.Trigger>
      <DropdownMenu.Portal>
        <DropdownMenu.Content align='end' sideOffset={5} className='z-30 min-w-[170px] rounded-lg border bg-background p-1 shadow-float'>
          <DropdownMenu.Item
            className='flex h-8 cursor-pointer items-center rounded-sm px-[9px] outline-none data-highlighted:bg-accent max-[900px]:h-11'
            onSelect={() => {
              signOut.mutate()
            }}
          >
            {t`Sign out`}
          </DropdownMenu.Item>
        </DropdownMenu.Content>
      </DropdownMenu.Portal>
    </DropdownMenu.Root>
  )
}
