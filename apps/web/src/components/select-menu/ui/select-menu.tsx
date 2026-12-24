import { t } from '@lingui/core/macro'
import { ArrowDown01Icon, Tick02Icon } from '@hugeicons/core-free-icons'
import { DropdownMenu } from 'radix-ui'
import { Icon } from '@/components/icon/ui/icon'

export interface SelectOption<Id extends string | number> {
  id: Id
  label: string
}

interface SelectMenuProps<Id extends string | number> {
  /** What is chosen, for screen readers. */
  label: string
  value: Id
  options: readonly SelectOption<Id>[]
  onChange: (id: Id) => void
}

/** One choice among a few, written on its button. */
export function SelectMenu<Id extends string | number>({ label, value, options, onChange }: Readonly<SelectMenuProps<Id>>) {
  const chosen = options.find((option) => option.id === value)?.label ?? ''

  return (
    <DropdownMenu.Root modal={false}>
      <DropdownMenu.Trigger
        aria-label={t`${label}: ${chosen}`}
        className='inline-flex h-[31px] items-center justify-center gap-2 rounded-md border bg-background px-[11px] font-medium whitespace-nowrap hover:border-muted-foreground max-[680px]:h-10'
      >
        {chosen}
        <Icon icon={ArrowDown01Icon} size={15} className='text-muted-foreground' />
      </DropdownMenu.Trigger>
      <DropdownMenu.Portal>
        <DropdownMenu.Content align='end' sideOffset={5} className='z-20 min-w-[190px] rounded-lg border bg-background p-1 shadow-float'>
          <DropdownMenu.RadioGroup value={String(value)}>
            {options.map((option) => (
              <DropdownMenu.RadioItem
                key={option.id}
                value={String(option.id)}
                onSelect={() => {
                  onChange(option.id)
                }}
                className='flex h-8 cursor-pointer items-center justify-between gap-5 rounded-sm px-[9px] outline-none data-highlighted:bg-accent max-[680px]:h-11'
              >
                {option.label}
                <DropdownMenu.ItemIndicator>
                  <Icon icon={Tick02Icon} size={16} />
                </DropdownMenu.ItemIndicator>
              </DropdownMenu.RadioItem>
            ))}
          </DropdownMenu.RadioGroup>
        </DropdownMenu.Content>
      </DropdownMenu.Portal>
    </DropdownMenu.Root>
  )
}
