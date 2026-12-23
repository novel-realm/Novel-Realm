import type { ReactNode } from 'react'

const SIDE_LAYERS = [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12]
const LAYER_DEPTH = 0.0062

/** A phone turned a little towards the text on its left. */
export function TurnedPhone({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <div className='phone-scene motion-safe:animate-in motion-safe:duration-700 motion-safe:slide-in-from-bottom-15'>
      <div className='phone-turned'>
        <div className='phone-cast-shadow' />
        {SIDE_LAYERS.map((layer) => (
          <span
            key={layer}
            className='phone-side'
            style={{ transform: `translateZ(calc(var(--phone-width) * ${String(-LAYER_DEPTH * layer)}))` }}
          />
        ))}
        <div className='phone'>{children}</div>
      </div>
    </div>
  )
}
