import { i18n, type MessageDescriptor } from '@lingui/core'
import { FIELD_CLASSES, FormField } from '@/components/form-field/ui/form-field'

interface ChoiceFieldProps<Choice extends string> {
  label: string
  /** Every choice with its words, in the order they are offered. */
  labels: Readonly<Record<Choice, MessageDescriptor>>
  value: Choice
  onChange: (choice: Choice) => void
}

/** One choice of a form among the values of the contract. */
export function ChoiceField<Choice extends string>({ label, labels, value, onChange }: Readonly<ChoiceFieldProps<Choice>>) {
  const choices = Object.keys(labels) as Choice[]

  return (
    <FormField label={label}>
      <select
        value={value}
        onChange={(event) => {
          onChange(event.target.value as Choice)
        }}
        className={FIELD_CLASSES}
      >
        {choices.map((choice) => (
          <option key={choice} value={choice}>
            {i18n.t(labels[choice])}
          </option>
        ))}
      </select>
    </FormField>
  )
}
