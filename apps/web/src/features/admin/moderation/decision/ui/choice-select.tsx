import { FIELD_CLASSES, FormField } from '@/components/form-field/ui/form-field'

interface ChoiceSelectProps<Id extends string | null> {
  label: string
  value: Id
  options: readonly { id: Id; label: string }[]
  onChange: (id: Id) => void
}

/** A field with a few known answers; null stands for none. */
export function ChoiceSelect<Id extends string | null>({ label, value, options, onChange }: Readonly<ChoiceSelectProps<Id>>) {
  return (
    <FormField label={label}>
      <select
        value={value ?? ''}
        onChange={(event) => {
          const chosen = options.find((option) => (option.id ?? '') === event.target.value)

          if (chosen !== undefined) onChange(chosen.id)
        }}
        className={FIELD_CLASSES}
      >
        {options.map((option) => (
          <option key={option.id} value={option.id ?? ''}>
            {option.label}
          </option>
        ))}
      </select>
    </FormField>
  )
}
