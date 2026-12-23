/** A bend of the rift, in thousandths of the hero: how far along it is, where its middle stands, and half its width. */
export interface RiftBend {
  along: number
  middle: number
  halfWidth: number
}

/** A face of the far wall, by the light it takes. */
export interface RiftFace {
  tone: 'lit' | 'plain' | 'shaded'
  corners: Point[]
}

export interface Point {
  x: number
  y: number
}
