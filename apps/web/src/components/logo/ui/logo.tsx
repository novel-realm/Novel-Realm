import { cn } from '@/lib/styling/class-names'

interface LogoIconProps {
  className?: string
}

/** The quill of the brand, the path of the launcher icon of the app, in the accent of the theme. */
export function LogoIcon({ className }: Readonly<LogoIconProps>) {
  return (
    <svg viewBox='27.4 28.7 52 52' className={cn('size-8 fill-primary', className)} aria-hidden='true'>
      <path d='M75,30 C63,31 51,36 45,45 L43,51 L43,46 C37,52 35,60 36,66 C44,55 54,46 64,40 C52,50 42,62 33,76 Q31.8,78.1 33.4,78.8 Q34.6,79.4 36,77.4 L41,70 C50,69 57,65 62,59 L54,60 C62,56 68,52 71,45 L63,47 C70,43 74,37 75,30 Z' />
    </svg>
  )
}
