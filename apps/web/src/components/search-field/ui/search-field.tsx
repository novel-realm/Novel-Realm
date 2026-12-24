import { Search01Icon } from '@hugeicons/core-free-icons'
import { Icon } from '@/components/icon/ui/icon'

interface SearchFieldProps {
  label: string
  value: string
  onChange: (value: string) => void
}

/** Filters the table under it as it is typed in. */
export function SearchField({ label, value, onChange }: Readonly<SearchFieldProps>) {
  return (
    <label className='flex h-[31px] w-[230px] items-center gap-2 rounded-md border px-[9px] text-muted-foreground focus-within:border-primary max-[1180px]:w-full max-[680px]:h-10'>
      <Icon icon={Search01Icon} size={16} />
      <input
        type='search'
        aria-label={label}
        placeholder={label}
        value={value}
        onChange={(event) => {
          onChange(event.target.value)
        }}
        className='w-full min-w-0 bg-transparent text-foreground outline-none placeholder:text-muted-foreground max-[680px]:text-base'
      />
    </label>
  )
}
