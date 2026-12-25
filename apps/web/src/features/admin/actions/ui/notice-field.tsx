import { t } from '@lingui/core/macro'
import { FIELD_CLASSES, FormField } from '@/components/form-field/ui/form-field'
import { cn } from '@/lib/styling/class-names'

const LONGEST_NOTICE = 1000

interface NoticeFieldProps {
  pseudo: string
  notice: string
  onChange: (notice: string) => void
}

/** The mail to a member, as it will leave. */
export function NoticeField({ pseudo, notice, onChange }: Readonly<NoticeFieldProps>) {
  return (
    <>
      <FormField label={t`Message sent to ${pseudo}`}>
        <textarea
          maxLength={LONGEST_NOTICE}
          value={notice}
          onChange={(event) => {
            onChange(event.target.value)
          }}
          className={cn(FIELD_CLASSES, 'h-[84px] resize-y py-2 max-[680px]:h-[104px]')}
        />
      </FormField>
      <p className='mt-1.5 text-muted-foreground'>
        {notice.trim() === '' ? t`Without a text, no mail leaves.` : t`By mail in 2 min, unless you undo it.`}
      </p>
    </>
  )
}
