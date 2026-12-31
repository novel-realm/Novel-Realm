import type { Translated } from '../../language/types/language.types'
import { DISCORD_INVITE } from '../../links/constants/community.constants'
import type { PrivacyCopy } from '../types/privacy.types'

/** The day the text below last changed. */
export const PRIVACY_UPDATED_ON = '2026-12-31'

export const PRIVACY_COPY: Translated<PrivacyCopy> = {
  fr: {
    title: 'Politique de confidentialité',
    updated: 'Mise à jour le',
    introduction:
      'Novel Realm est une app gratuite, open source et sans publicité. Cette page dit ce qu’on garde sur toi, pourquoi, et comment l’effacer. On ne vend rien, et on ne transmet rien à d’autres que les services cités plus bas.',
    subjects: [
      {
        title: 'Ce qu’on garde',
        items: [
          [
            { strong: 'Ton compte' },
            '\u00a0: adresse e-mail, pseudo, mot de passe (chiffré, même nous ne pouvons pas le lire), langue, et la photo, la bannière ou la bio si tu en mets.',
          ],
          [
            { strong: 'Ta lecture' },
            '\u00a0: bibliothèque, catégories, chapitres lus, historique, temps de lecture, citations et réglages.',
          ],
          [{ strong: 'Ce que tu écris' }, '\u00a0: commentaires, avis, publications, réactions, images et messages privés.'],
          [{ strong: 'Tes téléphones' }, '\u00a0: un identifiant par téléphone, la version de l’app et la dernière activité.'],
        ],
        note: ['Ton adresse IP sert à bloquer les tentatives de connexion en série. Elle n’est pas gardée avec ton compte.'],
      },
      {
        title: 'À quoi ça sert',
        paragraphs: [
          [
            'À retrouver ta bibliothèque sur un autre téléphone, à t’envoyer tes notifications, à cacher les spoilers des chapitres que tu n’as pas lus, et à faire vivre et modérer la communauté.',
          ],
          [
            'On regarde aussi les romans lus et le temps de lecture pour améliorer l’app. Si ton profil est privé, on ne voit pas les titres que tu lis. L’app ne contient aucun outil de statistiques extérieur.',
          ],
        ],
      },
      {
        title: 'Messages privés',
        paragraphs: [
          [
            'Ils sont gardés sur notre serveur, sans chiffrement de bout en bout. L’équipe ne voit un message que si la personne qui l’a reçu le signale.',
          ],
        ],
      },
      {
        title: 'Services extérieurs',
        paragraphs: [['L’app a besoin de quelques services, qui ont leurs propres règles\u00a0:']],
        items: [
          [
            { strong: 'Google', href: 'https://policies.google.com/privacy' },
            ' livre les notifications, avec le texte qu’elles affichent, et envoie nos e-mails. L’aperçu des messages privés se coupe dans les paramètres.',
          ],
          [
            { strong: 'Cloudflare', href: 'https://www.cloudflare.com/privacypolicy/' },
            ' protège notre serveur\u00a0: les échanges entre l’app et lui passent par Cloudflare.',
          ],
          [
            { strong: 'KLIPY', href: 'https://klipy.com/support/privacy-policy' },
            ' fournit les GIF. Il reçoit les mots que tu cherches, sans savoir qui les cherche, et ton adresse IP quand un GIF s’affiche.',
          ],
          [
            { strong: 'GitHub', href: 'https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement' },
            ' héberge les mises à jour de l’app et la liste des sites.',
          ],
        ],
      },
      {
        title: 'Les sites que tu lis',
        paragraphs: [
          [
            'L’app ouvre ces sites directement depuis ton téléphone, comme un navigateur. Ils voient ton adresse IP et ont leurs propres règles, que nous ne contrôlons pas.',
          ],
        ],
      },
      { title: 'Plantages', paragraphs: [['Si l’app plante, elle ne nous envoie rien toute seule.']] },
      {
        title: 'Supprimer ton compte',
        paragraphs: [['Dans l’app\u00a0: Paramètres, Compte, Supprimer mon compte.']],
        items: [
          [
            { strong: 'Effacés tout de suite' },
            '\u00a0: ton adresse e-mail, ton mot de passe, ton profil, ta bibliothèque, ton historique et tes citations.',
          ],
          [
            { strong: 'Gardés sous le nom «\u00a0Compte supprimé\u00a0»' },
            '\u00a0: tes commentaires, avis, publications, réactions et messages envoyés. Efface-les avant si tu ne veux pas les laisser.',
          ],
          [
            { strong: 'Gardés un moment' },
            '\u00a0: les sauvegardes du serveur, 14 jours, et la copie d’un contenu signalé, 90 jours après la décision de l’équipe, ou 180 jours sans décision.',
          ],
        ],
      },
      {
        title: 'Tes droits',
        paragraphs: [
          [
            'Tu peux demander une copie de tes données, les faire corriger ou les faire effacer. Si notre réponse ne te va pas, tu peux t’adresser à l’autorité de ton pays, ',
            { text: 'la CNIL', href: 'https://www.cnil.fr/fr/plaintes' },
            ' en France.',
          ],
        ],
      },
      { title: 'Changements', paragraphs: [['Si cette page change, la date en haut change aussi.']] },
      {
        title: 'Nous écrire',
        paragraphs: [['Pour une question ou une demande, viens sur ', { text: 'notre Discord', href: DISCORD_INVITE }, '.']],
      },
    ],
  },
  en: {
    title: 'Privacy policy',
    updated: 'Updated',
    introduction:
      'Novel Realm is a free, open source app without ads. This page says what we keep about you, why, and how to erase it. We sell nothing, and we pass nothing on to anyone but the services named below.',
    subjects: [
      {
        title: 'What we keep',
        items: [
          [
            { strong: 'Your account' },
            ': email address, username, password (encrypted, not even we can read it), language, and a picture, banner or bio if you add one.',
          ],
          [{ strong: 'Your reading' }, ': library, categories, chapters read, history, reading time, quotes and settings.'],
          [{ strong: 'What you write' }, ': comments, reviews, posts, reactions, pictures and private messages.'],
          [{ strong: 'Your phones' }, ': an identifier for each phone, the version of the app and the last activity.'],
        ],
        note: ['Your IP address is used to block repeated sign-in attempts. It is not kept with your account.'],
      },
      {
        title: 'What it is for',
        paragraphs: [
          [
            'To bring your library back on another phone, send your notifications, hide the spoilers of chapters you have not read, and run and moderate the community.',
          ],
          [
            'We also look at which novels are read and for how long, to improve the app. If your profile is private, we do not see the titles you read. The app contains no outside analytics tool.',
          ],
        ],
      },
      {
        title: 'Private messages',
        paragraphs: [
          [
            'They are kept on our server, without end-to-end encryption. The team sees a message only if the person who received it reports it.',
          ],
        ],
      },
      {
        title: 'Outside services',
        paragraphs: [['The app needs a few services, which have their own rules:']],
        items: [
          [
            { strong: 'Google', href: 'https://policies.google.com/privacy' },
            ' delivers the notifications, with the text they show, and sends our emails. You can turn off the preview of private messages in the settings.',
          ],
          [
            { strong: 'Cloudflare', href: 'https://www.cloudflare.com/privacypolicy/' },
            ' protects our server: what the app and the server exchange goes through Cloudflare.',
          ],
          [
            { strong: 'KLIPY', href: 'https://klipy.com/support/privacy-policy' },
            ' provides the GIFs. It receives the words you search for, without knowing who searches, and your IP address when a GIF is shown.',
          ],
          [
            { strong: 'GitHub', href: 'https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement' },
            ' hosts the updates of the app and the list of sites.',
          ],
        ],
      },
      {
        title: 'The sites you read',
        paragraphs: [
          [
            'The app opens these sites straight from your phone, like a browser. They see your IP address and have their own rules, which we do not control.',
          ],
        ],
      },
      { title: 'Crashes', paragraphs: [['If the app crashes, it sends us nothing by itself.']] },
      {
        title: 'Deleting your account',
        paragraphs: [['In the app: Settings, Account, Delete my account.']],
        items: [
          [{ strong: 'Erased at once' }, ': your email address, password, profile, library, history and quotes.'],
          [
            { strong: 'Kept under the name “Deleted account”' },
            ': your comments, reviews, posts, reactions and the messages you sent. Delete them first if you do not want to leave them.',
          ],
          [
            { strong: 'Kept for a while' },
            ': the backups of the server, 14 days, and the copy of reported content, 90 days after the decision of the team, or 180 days without one.',
          ],
        ],
      },
      {
        title: 'Your rights',
        paragraphs: [
          [
            'You can ask for a copy of your data, and have it corrected or erased. If our answer does not suit you, you can turn to the authority of your country, such as ',
            { text: 'the CNIL', href: 'https://www.cnil.fr/fr/plaintes' },
            ' in France.',
          ],
        ],
      },
      { title: 'Changes', paragraphs: [['If this page changes, so does the date at the top.']] },
      { title: 'Contact us', paragraphs: [['For a question or a request, join ', { text: 'our Discord', href: DISCORD_INVITE }, '.']] },
    ],
  },
}
