/** Words of a passage: plain, led to an address, or set in bold, with or without an address. */
export type PassagePart = string | { text: string; href: string } | { strong: string; href?: string }

export type Passage = PassagePart[]

/** A subject of the policy: its paragraphs, then its list, then a last word on that list. */
export interface PrivacySubject {
  title: string
  paragraphs?: Passage[]
  items?: Passage[]
  note?: Passage
}

export interface PrivacyCopy {
  title: string
  updated: string
  introduction: string
  subjects: PrivacySubject[]
}
