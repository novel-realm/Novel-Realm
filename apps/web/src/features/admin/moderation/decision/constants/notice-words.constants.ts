import type { Move } from '../types/choice.types'

/** What a decision did, as the mail to the member says it: in English, like every mail of the team. */
export const HAPPENED: Readonly<Record<Move, (chapter: string) => string>> = {
  MARK_SPOILER: () => 'Your message is now marked as a spoiler: readers tap it to read it.',
  HIDE: () => 'Your message has been hidden.',
  HIDE_UNTIL_CHAPTER: (chapter) => `Only readers who have reached chapter ${chapter} can see your post.`,
  CLEAR_PROFILE: () => 'Your picture and your bio have been removed.',
  WARN: () => 'This is a warning about something you posted.',
}
