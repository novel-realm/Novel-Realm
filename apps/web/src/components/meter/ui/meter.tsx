/** A share between 0 and 1, drawn. The number stands in the column beside it, so screen readers skip the drawing. */
export function Meter({ share }: Readonly<{ share: number }>) {
  const width = Math.max(0, Math.min(1, share)) * 100

  return (
    <span aria-hidden='true' className='inline-block h-1.5 w-full min-w-[46px] overflow-hidden rounded-[1px] bg-accent align-middle'>
      <span className='block h-full bg-series' style={{ width: `${String(width)}%` }} />
    </span>
  )
}
