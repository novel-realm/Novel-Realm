import type { Translated } from '../../language/types/language.types'
import type { CaptureName } from '../types/capture.types'

export const CAPTURE_ALTS: Record<CaptureName, Translated<string>> = {
  library: {
    fr: 'La bibliothèque de l’app, avec ses romans sur deux colonnes',
    en: 'The library of the app, with its novels in two columns',
  },
  passage: {
    fr: 'Un paragraphe de Dracula dans le lecteur, avec six réactions et cinq commentaires',
    en: 'A paragraph of Dracula in the reader, with six reactions and five comments',
  },
  comments: {
    fr: 'Les commentaires ouverts sous le paragraphe',
    en: 'The comments opened under the paragraph',
  },
  feed: {
    fr: 'Le Fil, avec une citation de Dracula et la question de Kaito',
    en: 'The Feed, with a quote from Dracula and the question of Kaito',
  },
  thread: {
    fr: 'La question de Kaito, qui cherche un roman, et quatre réponses',
    en: 'The question of Kaito, who is looking for a novel, and four replies',
  },
}
