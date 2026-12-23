import type { Translated } from '../../language/types/language.types'

export const PASSAGE_COPY: Translated<{ title: string; text: string }> = {
  fr: {
    title: 'Personne ne devrait lire ça tout seul.',
    text: 'Les commentaires sont sous le paragraphe, pas au bout du chapitre. Tu les ouvres, tu réponds, tu refermes : ta page n’a pas bougé.',
  },
  en: {
    title: 'Nobody should read this alone.',
    text: 'Comments sit under the paragraph, not at the end of the chapter. Open them, reply, close them: your page has not moved.',
  },
}
