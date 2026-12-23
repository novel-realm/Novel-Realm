import type { Translated } from '../../language/types/language.types'

interface ClosingCopy {
  title: string
  facts: { subject: string; text: string }[]
  qrCode: string
  credits: string
}

export const CLOSING_COPY: Translated<ClosingCopy> = {
  fr: {
    title: 'C’est gratuit.',
    facts: [
      { subject: 'Sans publicité', text: 'Et sans abonnement : tout est ouvert dès l’installation.' },
      { subject: 'Tes sites', text: 'L’app ne contient aucun roman. Tu ajoutes les sites que tu lis déjà.' },
      { subject: 'Ton compte', text: 'Il garde ta bibliothèque et ta progression si tu changes de téléphone.' },
      { subject: 'Android 8 ou plus', text: 'Il n’y a pas de version iPhone.' },
      { subject: 'Installation', text: 'Android demande si tu acceptes une app venue de ton navigateur. Dis oui, puis ouvre le fichier.' },
      { subject: 'Mises à jour', text: 'L’app te prévient quand une nouvelle version sort.' },
    ],
    qrCode: 'Code à scanner avec ton téléphone pour télécharger l’app',
    credits:
      'Captures faites avec des comptes de démonstration. Texte : Dracula, Bram Stoker, 1897. Les couvertures appartiennent à leurs auteurs et à leurs éditeurs.',
  },
  en: {
    title: 'It’s free.',
    facts: [
      { subject: 'No ads', text: 'And no subscription: everything is open from the start.' },
      { subject: 'Your sites', text: 'The app contains no novels. You add the sites you already read.' },
      { subject: 'Your account', text: 'It keeps your library and your progress when you change phones.' },
      { subject: 'Android 8 or later', text: 'There is no iPhone version.' },
      { subject: 'Installing', text: 'Android asks whether you accept an app from your browser. Say yes, then open the file.' },
      { subject: 'Updates', text: 'The app tells you when a new version is out.' },
    ],
    qrCode: 'Code to scan with your phone to download the app',
    credits: 'Screens taken with demo accounts. Text: Dracula, Bram Stoker, 1897. Covers belong to their authors and publishers.',
  },
}
