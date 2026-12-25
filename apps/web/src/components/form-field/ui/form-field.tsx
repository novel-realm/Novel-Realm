import type { ReactNode } from 'react'
import { cn } from '@/lib/styling/class-names'

/** The look of a field: give it to the `input`, the `select` or the `textarea` a `FormField` holds. */
export const FIELD_CLASSES =
  'block h-[33px] w-full rounded-md border bg-background px-2 text-foreground max-[680px]:h-[42px] max-[680px]:text-base'

interface FormFieldProps {
  label: string
  className?: string | undefined
  children: ReactNode
}

/** A field of a form under its name. */
export function FormField({ label, className, children }: Readonly<FormFieldProps>) {
  return (
    <label className={cn('mt-3.5 block', className)}>
      <span className='mb-[5px] block text-muted-foreground'>{label}</span>
      {children}
    </label>
  )
}
