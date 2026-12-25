package com.marcosbox.quattrino.ui

/** Testi presenti solo nell’app Android: testo inglese → francese, spagnolo, tedesco (vedi `tr`). */
private val ONLY_FR = mapOf(
    "Invalid payment method." to "Moyen de paiement non valide.",
    "Category not suitable or not available." to "Catégorie inadaptée ou indisponible.",
    "This item no longer exists." to "Cet élément n’existe plus.",
    "The name must be 1 to 40 characters long." to "Le nom doit comporter de 1 à 40 caractères.",
    "A category with this name already exists." to "Une catégorie porte déjà ce nom.",
    "The end date can’t be before the start date." to "La date de fin ne peut pas précéder celle de début.",
    "Invalid frequency." to "Fréquence non valide.",
    "Invalid date." to "Date non valide.",
    "Account does not exist." to "Ce compte n’existe pas.",
    "Choose two different accounts." to "Choisissez deux comptes différents.",
    "This file is not a Quattrino backup." to "Ce fichier n’est pas une sauvegarde Quattrino.",
    "Invalid backup file." to "Fichier de sauvegarde non valide.",
    "The data comes from a newer version of the app." to "Les données proviennent d’une version plus récente de l’application.",
    "Wrong passphrase or tampered file." to "Phrase secrète incorrecte ou fichier altéré.",
    "Wrong code." to "Code incorrect.",
    "Wrong email or password." to "E-mail ou mot de passe incorrect.",
    "Too many attempts: try again in a few minutes." to "Trop de tentatives : réessayez dans quelques minutes.",
    "Google access not granted." to "Accès à Google non accordé.",
    "Optional. Without it, the data stays only on this phone." to "Facultative. Sans elle, les données restent uniquement sur ce téléphone.",
    "Your site sign-in expired: sign in again." to "La connexion au site a expiré : reconnectez-vous.",
    "The address where you installed your own Quattrino web app." to "L’adresse où vous avez installé votre web app Quattrino.",
    "No server yet? See how to install the web app" to "Pas de serveur ? Voyez comment installer la web app",
    "For fairly experienced users. For something simpler, use Google Drive." to "Pour les utilisateurs un peu expérimentés. Pour faire plus simple, utilisez Google Drive.",
    "Your server address" to "Adresse de votre serveur",
    "Continue" to "Continuer",
    "New phone: enter the code sent by email." to "Nouveau téléphone : saisissez le code reçu par e-mail.",
    "Code" to "Code",
    "Sign in" to "Se connecter",
    "The password is not saved. Data on the server isn’t encrypted with a passphrase: the site sign-in protects it." to "Le mot de passe n’est pas enregistré. Les données du serveur ne sont pas chiffrées par une phrase secrète : la connexion au site les protège.",
    "Data is encrypted with your passphrase and stored in the app’s hidden folder on your Google Drive. If you lose the passphrase it can’t be recovered." to "Les données sont chiffrées avec votre phrase secrète et enregistrées dans le dossier caché de l’application sur votre Google Drive. Si vous perdez la phrase, elles sont irrécupérables.",
    "Choose Google account" to "Choisir le compte Google",
    "Your sign-in expired: disconnect and reconnect." to "Votre connexion a expiré : déconnectez puis reconnectez.",
    "Without the lock the data sits unencrypted in the app’s private storage. With the lock it is encrypted (AES-256) and opens only with the passphrase." to "Sans verrouillage, les données sont en clair dans la mémoire privée de l’application. Avec le verrouillage, elles sont chiffrées (AES-256) et ne s’ouvrent qu’avec la phrase secrète.",
    "Photo not available on this phone." to "Photo indisponible sur ce téléphone.",
    "The saved data can’t be read. A copy was kept: restore a backup." to "Les données enregistrées sont illisibles. Une copie a été conservée : restaurez une sauvegarde.",
)

private val ONLY_ES = mapOf(
    "Invalid payment method." to "Método de pago no válido.",
    "Category not suitable or not available." to "Categoría no adecuada o no disponible.",
    "This item no longer exists." to "Este elemento ya no existe.",
    "The name must be 1 to 40 characters long." to "El nombre debe tener de 1 a 40 caracteres.",
    "A category with this name already exists." to "Ya existe una categoría con este nombre.",
    "The end date can’t be before the start date." to "La fecha de fin no puede ser anterior a la de inicio.",
    "Invalid frequency." to "Frecuencia no válida.",
    "Invalid date." to "Fecha no válida.",
    "Account does not exist." to "La cuenta no existe.",
    "Choose two different accounts." to "Elige dos cuentas distintas.",
    "This file is not a Quattrino backup." to "El archivo no es una copia de Quattrino.",
    "Invalid backup file." to "Archivo de copia no válido.",
    "The data comes from a newer version of the app." to "Los datos proceden de una versión más nueva de la app.",
    "Wrong passphrase or tampered file." to "Frase incorrecta o archivo alterado.",
    "Wrong code." to "Código incorrecto.",
    "Wrong email or password." to "Correo o contraseña incorrectos.",
    "Too many attempts: try again in a few minutes." to "Demasiados intentos: vuelve a probar en unos minutos.",
    "Google access not granted." to "Acceso a Google no concedido.",
    "Optional. Without it, the data stays only on this phone." to "Opcional. Sin ella, los datos se quedan solo en este teléfono.",
    "Your site sign-in expired: sign in again." to "El acceso al sitio ha caducado: entra de nuevo.",
    "The address where you installed your own Quattrino web app." to "La dirección donde instalaste tu web app de Quattrino.",
    "No server yet? See how to install the web app" to "¿No tienes servidor? Mira cómo instalar la web app",
    "For fairly experienced users. For something simpler, use Google Drive." to "Para usuarios con algo de experiencia. Si prefieres algo más sencillo, usa Google Drive.",
    "Your server address" to "Dirección de tu servidor",
    "Continue" to "Continuar",
    "New phone: enter the code sent by email." to "Teléfono nuevo: escribe el código recibido por correo.",
    "Code" to "Código",
    "Sign in" to "Entrar",
    "The password is not saved. Data on the server isn’t encrypted with a passphrase: the site sign-in protects it." to "La contraseña no se guarda. Los datos del servidor no se cifran con una frase: los protege el acceso al sitio.",
    "Data is encrypted with your passphrase and stored in the app’s hidden folder on your Google Drive. If you lose the passphrase it can’t be recovered." to "Los datos se cifran con tu frase y se guardan en la carpeta oculta de la app en tu Google Drive. Si pierdes la frase, no se pueden recuperar.",
    "Choose Google account" to "Elegir cuenta de Google",
    "Your sign-in expired: disconnect and reconnect." to "Tu sesión ha caducado: desconecta y vuelve a conectar.",
    "Without the lock the data sits unencrypted in the app’s private storage. With the lock it is encrypted (AES-256) and opens only with the passphrase." to "Sin bloqueo los datos están sin cifrar en la memoria privada de la app. Con el bloqueo se cifran (AES-256) y solo se abren con la frase.",
    "Photo not available on this phone." to "Foto no disponible en este teléfono.",
    "The saved data can’t be read. A copy was kept: restore a backup." to "No se pueden leer los datos guardados. Se ha conservado una copia: restaura un backup.",
)

private val ONLY_DE = mapOf(
    "Invalid payment method." to "Ungültige Zahlungsart.",
    "Category not suitable or not available." to "Kategorie unpassend oder nicht verfügbar.",
    "This item no longer exists." to "Dieser Eintrag existiert nicht mehr.",
    "The name must be 1 to 40 characters long." to "Der Name muss 1 bis 40 Zeichen lang sein.",
    "A category with this name already exists." to "Eine Kategorie mit diesem Namen gibt es schon.",
    "The end date can’t be before the start date." to "Das Enddatum darf nicht vor dem Startdatum liegen.",
    "Invalid frequency." to "Ungültige Häufigkeit.",
    "Invalid date." to "Ungültiges Datum.",
    "Account does not exist." to "Konto existiert nicht.",
    "Choose two different accounts." to "Wähle zwei verschiedene Konten.",
    "This file is not a Quattrino backup." to "Die Datei ist kein Quattrino-Backup.",
    "Invalid backup file." to "Ungültige Backup-Datei.",
    "The data comes from a newer version of the app." to "Die Daten stammen aus einer neueren Version der App.",
    "Wrong passphrase or tampered file." to "Falsche Passphrase oder veränderte Datei.",
    "Wrong code." to "Falscher Code.",
    "Wrong email or password." to "E-Mail oder Passwort falsch.",
    "Too many attempts: try again in a few minutes." to "Zu viele Versuche: in einigen Minuten erneut probieren.",
    "Google access not granted." to "Google-Zugriff nicht erlaubt.",
    "Optional. Without it, the data stays only on this phone." to "Optional. Ohne sie bleiben die Daten nur auf diesem Telefon.",
    "Your site sign-in expired: sign in again." to "Die Anmeldung an der Website ist abgelaufen: Bitte erneut anmelden.",
    "The address where you installed your own Quattrino web app." to "Die Adresse, unter der du deine eigene Quattrino-Web-App installiert hast.",
    "No server yet? See how to install the web app" to "Noch kein Server? So installierst du die Web-App",
    "For fairly experienced users. For something simpler, use Google Drive." to "Für etwas erfahrene Nutzer. Einfacher geht es mit Google Drive.",
    "Your server address" to "Adresse deines Servers",
    "Continue" to "Weiter",
    "New phone: enter the code sent by email." to "Neues Telefon: Gib den per E-Mail erhaltenen Code ein.",
    "Code" to "Code",
    "Sign in" to "Anmelden",
    "The password is not saved. Data on the server isn’t encrypted with a passphrase: the site sign-in protects it." to "Das Passwort wird nicht gespeichert. Die Serverdaten sind nicht mit einer Passphrase verschlüsselt: Geschützt werden sie durch die Anmeldung.",
    "Data is encrypted with your passphrase and stored in the app’s hidden folder on your Google Drive. If you lose the passphrase it can’t be recovered." to "Die Daten werden mit deiner Passphrase verschlüsselt und im versteckten App-Ordner deines Google Drive gespeichert. Ohne Passphrase lassen sie sich nicht wiederherstellen.",
    "Choose Google account" to "Google-Konto wählen",
    "Your sign-in expired: disconnect and reconnect." to "Deine Anmeldung ist abgelaufen: trennen und neu verbinden.",
    "Without the lock the data sits unencrypted in the app’s private storage. With the lock it is encrypted (AES-256) and opens only with the passphrase." to "Ohne Sperre liegen die Daten unverschlüsselt im privaten Speicher der App. Mit Sperre sind sie verschlüsselt (AES-256) und nur mit der Passphrase zugänglich.",
    "Photo not available on this phone." to "Foto auf diesem Telefon nicht verfügbar.",
    "The saved data can’t be read. A copy was kept: restore a backup." to "Die gespeicherten Daten sind nicht lesbar. Eine Kopie wurde aufbewahrt: Stelle ein Backup wieder her.",
)

internal val ONLY: Map<String, Map<String, String>> = mapOf("fr" to ONLY_FR, "es" to ONLY_ES, "de" to ONLY_DE)

internal val TEXTS: Map<String, Map<String, String>> = mapOf("it" to IT, "en" to EN, "fr" to FR, "es" to ES, "de" to DE)

/** Lingue offerte nelle Impostazioni: locale → nome. */
internal val LANGUAGES = listOf("it-IT" to "Italiano", "en-US" to "English", "fr-FR" to "Français", "es-ES" to "Español", "de-DE" to "Deutsch")

/** Lingua di un locale; se non è tradotta, italiano (come la web app). */
internal fun langOf(tag: String): String = tag.lowercase().substringBefore('-').takeIf { it in TEXTS } ?: "it"

/** Locale di partenza: la lingua del telefono se è tradotta, altrimenti inglese. */
internal fun defaultLocale(language: String): String =
    LANGUAGES.firstOrNull { it.first.startsWith("$language-") }?.first ?: "en-US"

/** Nomi delle categorie predefinite in tutte le lingue, per riconoscerli importando un file. */
internal fun categoryAliases(): Map<String, String> = TEXTS.values.flatMap { texts ->
    texts.filterKeys { it.startsWith("cat.") }.map { (key, name) -> name to "cat-" + key.removePrefix("cat.") }
}.toMap()
