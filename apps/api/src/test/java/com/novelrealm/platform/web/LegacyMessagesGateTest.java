package com.novelrealm.platform.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.Locale;
import java.util.Objects;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LegacyMessagesGateTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            VALIDATION_FAILED | Validation échouée
            MALFORMED_BODY | Le corps de la requête est invalide.
            INVALID_PARAMETER | Paramètre invalide : {0}.
            MISSING_PARAMETER | Paramètre manquant : {0}.
            SIZE_OUT_OF_RANGE | La taille doit être comprise entre {0} et {1}.
            FILE_TOO_LARGE | Fichier trop volumineux
            METHOD_NOT_ALLOWED | Cette méthode n’est pas autorisée.
            INTERNAL_ERROR | Une erreur interne est survenue.
            FIELD_REQUIRED | Ce champ est obligatoire.
            VALUE_TOO_SMALL | La valeur doit être supérieure ou égale à {0}.
            VALUE_TOO_LARGE | La valeur doit être inférieure ou égale à {0}.
            INVALID_ID | L’identifiant doit être positif.
            INVALID_FORMAT | Format invalide.
            UNSAFE_CHARACTER | Caractère non autorisé.
            PAGE_SIZE_OUT_OF_RANGE | Choisissez entre {0} et {1} résultats.
            INVALID_CURSOR | Curseur invalide.
            UPLOAD_MISSING | Aucun fichier reçu
            UPLOAD_UNSUPPORTED_FORMAT | Format non pris en charge (JPG, PNG ou WebP)
            UPLOAD_TOO_LARGE | Fichier trop volumineux (max {0} Mo)
            IMAGE_UNREADABLE | Image illisible (JPG ou PNG).
            IMAGE_TOO_LARGE | Image trop grande.
            STALE_SELECTION | La sélection a changé. Actualisez-la.
            CATEGORY_NOT_EMPTY | Le contenu de l’étagère a changé.
            CATEGORY_SELECTION_REQUIRED | Choisissez les étagères.
            INVALID_SELECTION | La sélection est invalide.
            REQUEST_INVALID | Requête invalide.
            AUTHENTICATION_REQUIRED | Connectez-vous pour continuer.
            ACCESS_FORBIDDEN | Accès refusé.
            RESOURCE_NOT_FOUND | Ressource introuvable.
            RESPONSE_NOT_ACCEPTABLE | Le format de réponse demandé est indisponible.
            REQUEST_CONFLICT | La requête est en conflit avec l’état actuel.
            RESOURCE_GONE | Cette ressource n’est plus disponible.
            UNSUPPORTED_MEDIA_TYPE | Type de contenu non pris en charge.
            TOO_MANY_REQUESTS | Trop de requêtes.
            SERVICE_UNAVAILABLE | Le service est indisponible.
            HTTP_ERROR | La requête a échoué (HTTP {0}).
            INVALID_CREDENTIALS | Email ou mot de passe incorrect
            EMAIL_TAKEN | Cette adresse e-mail est déjà utilisée
            PSEUDO_TAKEN | Ce pseudo est déjà utilisé
            PSEUDO_REQUIRED | Le pseudo est obligatoire
            PSEUDO_LENGTH | Le pseudo doit faire entre {0} et {1} caractères
            EMAIL_REQUIRED | L’email est obligatoire
            EMAIL_INVALID | L’email n’est pas valide
            EMAIL_LENGTH | L’email doit faire entre {0} et {1} caractères
            PASSWORD_REQUIRED | Le mot de passe est obligatoire
            PASSWORD_TOO_SHORT | Le mot de passe doit faire au moins {0} caractères
            PASSWORD_TOO_LONG | Le mot de passe ne peut pas dépasser {0} octets en UTF-8
            CURRENT_PASSWORD_REQUIRED | Le mot de passe actuel est obligatoire
            NEW_PASSWORD_REQUIRED | Le nouveau mot de passe est obligatoire
            LANGUAGE_INVALID | Le code de langue est invalide.
            BIO_TOO_LONG | La bio est limitée à {0} caractères
            WRONG_CURRENT_PASSWORD | Mot de passe actuel incorrect
            PASSWORD_MANAGED_BY_GOOGLE | Ce compte utilise la connexion Google : le mot de passe se gère chez Google
            USER_NOT_FOUND | Aucun utilisateur trouvé
            ADMIN_ONLY | Accès réservé à l’administration.
            TOO_MANY_ATTEMPTS | Trop de tentatives. Réessayez dans {0} minute(s).
            NOVEL_NOT_FOUND | Aucun roman trouvé
            CHAPTER_NOT_FOUND | Aucun chapitre trouvé
            REVIEW_NOT_FOUND | Vous n’avez pas encore donné d’avis sur ce roman
            REVIEW_TOO_LONG | Le commentaire ne peut pas dépasser {0} caractères
            RATING_OUT_OF_RANGE | La note doit être comprise entre {0} et {1}
            COMMENT_NOT_FOUND | Commentaire introuvable
            COMMENT_NOT_OWNED | Vous ne pouvez modifier que vos propres commentaires
            MESSAGE_EMPTY | Le message ne peut pas être vide
            MESSAGE_TOO_LONG | Le message ne peut pas dépasser {0,number,0} caractères
            TOO_MANY_MENTIONS | Un message ne peut pas mentionner plus de {0} personnes
            GIF_NOT_FROM_PICKER | Seuls les GIF du sélecteur sont acceptés
            GIF_URL_INVALID | URL de GIF invalide
            INVALID_VOTE | Un vote vaut +1 ou -1
            INVALID_EMOJI | Ce n’est pas un emoji valide
            GIFS_DISABLED | Les GIF ne sont pas configurés sur ce serveur (clé KLIPY absente)
            GIF_SEARCH_UNAVAILABLE | La recherche de GIF est indisponible pour le moment
            GIF_FAVORITE_LIMIT | Vous avez atteint la limite de {0} GIF favoris : retirez-en un pour en ajouter un autre
            GIF_FAVORITE_INVALID | Le GIF envoyé ne correspond pas à l’adresse
            GIF_FAVORITE_ID_REQUIRED | L’identifiant du GIF est obligatoire
            GIF_FAVORITE_ID_TOO_LONG | L’identifiant du GIF est trop long
            GIF_URL_REQUIRED | L’URL du GIF est obligatoire
            GIF_URL_TOO_LONG | L’URL du GIF est trop longue
            GIF_PREVIEW_URL_REQUIRED | L’URL de l’aperçu est obligatoire
            GIF_PREVIEW_URL_TOO_LONG | L’URL de l’aperçu est trop longue
            GIF_WIDTH_INVALID | La largeur du GIF est invalide
            GIF_HEIGHT_INVALID | La hauteur du GIF est invalide
            GIF_TITLE_TOO_LONG | Le titre du GIF est trop long
            GIF_FAVORITES_REQUIRED | La liste des GIF est obligatoire
            VOTE_REQUIRED | Le sens du vote est obligatoire
            GIF_ID_TOO_LONG | Identifiant de GIF trop long
            GIF_SIZE_INVALID | Taille de GIF invalide
            EMOJI_REQUIRED | L’emoji est obligatoire
            COMMENT_GIF_URL_TOO_LONG | URL de GIF trop longue
            GIF_FAVORITE_IMPORT_TOO_LARGE | Vous avez atteint la limite de {0} GIF favoris : retirez-en un pour en ajouter un autre
            ANNOTATION_NOT_FOUND | Annotation introuvable
            PASSAGE_NOT_IN_CHAPTER | Ce passage n’existe pas dans ce chapitre
            SELECTION_EMPTY | La sélection est vide
            SELECTION_SPLITS_CHARACTER | La sélection coupe un caractère
            QUOTE_TOO_LONG | Une citation ne peut pas dépasser {0} caractères
            QUOTE_NOT_FOUND | Citation introuvable
            BLOCK_REQUIRED | Le bloc est obligatoire
            BLOCK_INDEX_INVALID | Index de bloc invalide
            SELECTION_START_REQUIRED | Le début de la sélection est obligatoire
            SELECTION_START_INVALID | Début de sélection invalide
            SELECTION_END_REQUIRED | La fin de la sélection est obligatoire
            SELECTION_END_INVALID | Fin de sélection invalide
            QUOTE_CARD_UNKNOWN_SCHEMA | Version de carte inconnue.
            QUOTE_CARD_UNKNOWN_LOOK | Modèle de carte inconnu.
            QUOTE_CARD_UNKNOWN_RATIO | Format de carte inconnu.
            QUOTE_CARD_INVALID_PICTURE | Cadrage invalide.
            QUOTE_CARD_INVALID_CARD | Carte invalide.
            QUOTE_CARD_INVALID_PASSAGE | Passage invalide.
            QUOTE_CARD_LONG_REWRITE | Texte réécrit trop long.
            QUOTE_CARD_TOO_MANY_MARKS | Trois mots soulignés au plus.
            QUOTE_CARD_INVALID_LAYOUT | Disposition invalide.
            QUOTE_CARD_PHOTO_FIRST | Enregistrez la carte avant sa photo.
            NOTIFICATION_NOT_FOUND | Notification introuvable
            INVALID_NOTIFICATION_ID | Identifiant de notification invalide.
            PUSH_TOKEN_REQUIRED | Le jeton de l’appareil est obligatoire
            PUSH_TOKEN_TOO_LONG | Le jeton de l’appareil est trop long
            APP_VERSION_TOO_LONG | La version de l’app est trop longue
            NOTIFICATION_UNAVAILABLE | Notification indisponible.
            COMMUNITY_TERMS_REQUIRED | Acceptez les règles de la communauté pour participer.
            IMAGES_NOT_YET_ALLOWED | Les images sont disponibles un jour après la création de votre compte.
            SELF_TARGET | Choisissez un autre membre.
            RESOURCE_UNAVAILABLE | Ce contenu n’est plus disponible.
            POST_DISCUSSION_HIDDEN | Révélez cette publication pour ouvrir les échanges.
            REPLY_REQUIRED | Renseignez votre réponse.
            SOCIAL_TEXT_TOO_LONG | Texte trop long.
            INVALID_POST_CURSOR | Curseur de publication invalide.
            UNKNOWN_FEED | Fil inconnu.
            SOCIAL_ID_REQUIRED | Identifiant obligatoire.
            SOCIAL_ID_INVALID | Identifiant invalide.
            TOO_MANY_SHOWCASE_NOVELS | 'Choisissez {0,choice,0#{0,number,0}|3#trois|3<{0,number,0}} romans au maximum.'
            UNKNOWN_ACCENT | Couleur inconnue.
            SHELVES_NOT_DISTINCT | Choisissez des étagères distinctes de votre bibliothèque.
            NOVELS_NOT_DISTINCT | Choisissez des romans distincts.
            NOVEL_UNAVAILABLE | Roman indisponible.
            INVALID_COMMENT_CURSOR | Curseur de commentaire invalide.
            UNKNOWN_TIME_ZONE | Fuseau horaire inconnu.
            REPORT_REASON_REQUIRED | Renseignez le motif du signalement.
            CANNOT_REPORT_OWN_POST | Supprimez plutôt votre publication.
            CHAPTER_NOT_IN_POST_NOVEL | Choisissez un chapitre du roman de la publication.
            POST_TOO_LONG | 'Limitez votre publication à {0,choice,0#{0,number,0}|1000#1 000|1000<{0,number,0}} caractères.'
            TOO_MANY_IMAGES | Joignez au plus {0,number,0} images.
            ALT_TOO_LONG | Limitez la description à {0,number,0} caractères.
            POST_PASSAGE_HIDDEN | Révélez cette publication pour ouvrir le passage.
            INVALID_IDEMPOTENCY_KEY | Clé d’idempotence invalide.
            POST_SINGLE_ATTACHMENT | Joignez une seule chose : une carte, un avis ou des images.
            QUOTE_NOVEL_MISMATCH | Le roman ne correspond pas à la citation.
            QUOTE_CHAPTER_MISMATCH | Le chapitre ne correspond pas à la citation.
            QUOTE_ALREADY_POSTED | Cette citation est déjà publiée.
            REVIEW_NOVEL_MISMATCH | Le roman ne correspond pas à l’avis.
            REVIEW_ALREADY_POSTED | Cet avis est déjà publié.
            POST_EMPTY | Écrivez quelques mots ou ajoutez une image.
            POST_CHAPTER_NOVEL_MISMATCH | Le chapitre ne correspond pas au roman.
            IMAGE_EXPIRED | Image indisponible. Ajoutez-la de nouveau.
            POST_KEY_REUSED | Cette clé identifie une autre publication.
            POST_REMOVED | Publication retirée.
            MESSAGE_SELF_TARGET | Choisissez un autre membre.
            REQUEST_NOT_ACCEPTED | La demande doit être acceptée.
            CONVERSATION_UNAVAILABLE | Conversation ou message indisponible.
            MESSAGE_CLIENT_ID_REQUIRED | L’identifiant d’envoi est obligatoire.
            MESSAGE_KIND_REQUIRED | Choisissez un type de message.
            MESSAGE_GIF_URL_TOO_LONG | 'L’adresse du GIF dépasse {0,choice,0#{0,number,0}|2048#2 048|2048<{0,number,0}} caractères.'
            MESSAGE_GIF_PREVIEW_URL_TOO_LONG | 'L’adresse de l’aperçu du GIF dépasse {0,choice,0#{0,number,0}|2048#2 048|2048<{0,number,0}} caractères.'
            MESSAGE_GIF_ID_TOO_LONG | L’identifiant du GIF dépasse {0,number,0} caractères.
            INVALID_MESSAGE_GIF | Choisissez un GIF valide.
            INVALID_SHARED_OBJECT | Choisissez un objet valide.
            INVALID_MESSAGE_ID | Choisissez un message valide.
            TOO_MANY_MESSAGE_MENTIONS | 'Choisissez {0,choice,0#{0,number,0}|5#cinq|5<{0,number,0}} mentions au maximum.'
            MENTION_MEMBER_REQUIRED | Choisissez un membre.
            INVALID_MESSAGE_MEMBER | Choisissez un membre valide.
            MESSAGE_TEXT_REQUIRED | Écrivez un message.
            CONTENT_KIND_MISMATCH | Le contenu ne correspond pas au type du message.
            GIF_REQUIRED | Choisissez un GIF.
            MESSAGE_LENGTH | 'Écrivez entre {0,number,0} et {1,choice,0#{1,number,0}|2000#2 000|2000<{1,number,0}} caractères.'
            UNKNOWN_INBOX | Boîte inconnue.
            INVALID_CONVERSATION_CURSOR | Curseur de conversation invalide.
            RECIPIENT_REFUSES_MESSAGES | Ce membre ne reçoit pas vos messages.
            REQUEST_DECLINE_REQUIRED | Refusez la demande.
            NO_PENDING_REQUEST | Aucune demande à traiter.
            CONVERSATION_SORT_REQUIRES_ACCEPTANCE | Acceptez la demande avant de classer la conversation.
            PIN_LIMIT | 'Vous pouvez épingler {0,choice,0#{0,number,0}|3#trois|3<{0,number,0}} conversations.'
            TYPING_SIGNAL_REQUIRED | Précisez le signal de saisie.
            INVALID_MESSAGE_CURSOR | Choisissez un seul curseur de message valide.
            MESSAGE_NOT_EDITABLE | Ce message ne peut plus être modifié.
            EDIT_WINDOW_OVER | Le délai de modification de {0,number,0} minutes est écoulé.
            MESSAGE_REMOVED | Ce message a été retiré.
            MESSAGE_EMOJI_REQUIRED | Choisissez un emoji.
            REPORT_TARGET_REQUIRED | Choisissez une conversation ou un message reçu.
            PROFILE_UNAVAILABLE | La lecture du profil est indisponible.
            MESSAGE_PROJECTION_UNAVAILABLE | Lecture indisponible.
            MESSAGE_KEY_REUSED | Cette clé d’envoi désigne un autre message.
            MESSAGE_DELETED_BY_YOU | Vous avez supprimé ce message.
            MENTION_UNAVAILABLE | Une mention est indisponible.
            UNKNOWN_MESSAGING_RULE | Choisissez une règle ou le réglage du profil.
            SHARED_QUOTE_HIDDEN | Révélez la citation pour ouvrir le passage.
            """)
    void theFrenchMessageStaysReadableByReleasedClients(String name, String expected) throws IOException {
        ErrorKind code = Objects.requireNonNull(ErrorCatalog.codes().get(name), name);
        String owner = ErrorCatalogGateTest.owner(code);

        assertThat(ErrorCatalogGateTest.bundle(owner, Locale.FRENCH).getProperty(name)).isEqualTo(expected);
    }
}
