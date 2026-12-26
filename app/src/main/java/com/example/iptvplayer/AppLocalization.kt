package com.example.iptvplayer

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

object AppLocalization {
    private const val PREFS = "settings"
    private const val LANGUAGE_KEY = "language"
    private val supportedLanguages = setOf("fr", "en", "ar")

    fun language(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(LANGUAGE_KEY, "fr")
            ?.takeIf { it in supportedLanguages } ?: "fr"

    fun locale(context: Context): Locale = Locale.forLanguageTag(language(context))

    fun setLanguage(context: Context, language: String) {
        val normalized = if (language in supportedLanguages) language else "fr"
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(LANGUAGE_KEY, normalized).apply()
        AppCompatDelegate.setApplicationLocales(
            LocaleListCompat.create(Locale.forLanguageTag(normalized))
        )
    }

    fun applySavedLanguage(context: Context) {
        val locales = LocaleListCompat.create(locale(context))
        if (AppCompatDelegate.getApplicationLocales().toLanguageTags() != locales.toLanguageTags()) {
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }

    fun text(context: Context, value: String): String {
        if (value.isEmpty() || language(context) == "fr") return value
        return if (language(context) == "ar") {
            translate(arabic, value)
        } else {
            translate(english, value)
        }
    }

    private fun translate(table: Map<String, String>, value: String): String {
        table[value]?.let { return it }
        val isArabic = table === arabic

        fun prefix(
            source: String,
            english: String,
            arabic: String = english,
            translateRemainder: Boolean = false
        ): String? {
            if (!value.startsWith(source)) return null
            val remainder = value.removePrefix(source)
            return (if (isArabic) arabic else english) +
                if (translateRemainder) translate(table, remainder) else remainder
        }

        Regex("^Playlist locale : (\\d+) chaînes$").matchEntire(value)?.let { match ->
            return if (isArabic) "قائمة محلية: ${match.groupValues[1]} قنوات" else "Local playlist: ${match.groupValues[1]} channels"
        }
        Regex("^Aucun résultat pour « (.*) »$").matchEntire(value)?.let { match ->
            return if (isArabic) "لا توجد نتائج لـ « ${match.groupValues[1]} »" else "No results for “${match.groupValues[1]}”"
        }
        Regex("^Rappel ajouté : (.*) à (.*)$").matchEntire(value)?.let { match ->
            return if (isArabic) "تمت إضافة تذكير: ${match.groupValues[1]} عند ${match.groupValues[2]}" else "Reminder added: ${match.groupValues[1]} at ${match.groupValues[2]}"
        }
        Regex("^Saison (\\d+) \\((\\d+) épisodes, (\\d+) vus\\)$").matchEntire(value)?.let { match ->
            return if (isArabic) "الموسم ${match.groupValues[1]} (${match.groupValues[2]} حلقات، ${match.groupValues[3]} تمت مشاهدتها)" else "Season ${match.groupValues[1]} (${match.groupValues[2]} episodes, ${match.groupValues[3]} watched)"
        }
        Regex("^Épisodes \\((\\d+), (\\d+) vus\\)$").matchEntire(value)?.let { match ->
            return if (isArabic) "الحلقات (${match.groupValues[1]}، ${match.groupValues[2]} تمت مشاهدتها)" else "Episodes (${match.groupValues[1]}, ${match.groupValues[2]} watched)"
        }
        Regex("^(\\d+) éléments$").matchEntire(value)?.let { match ->
            return if (isArabic) "${match.groupValues[1]} عناصر" else "${match.groupValues[1]} items"
        }
        Regex("^Piste (\\d+)$").matchEntire(value)?.let { match ->
            return if (isArabic) "المسار ${match.groupValues[1]}" else "Track ${match.groupValues[1]}"
        }
        Regex("^S(\\d+) - (.*)$").matchEntire(value)?.let { match ->
            return if (isArabic) "الموسم ${match.groupValues[1]} - ${match.groupValues[2]}" else "Season ${match.groupValues[1]} - ${match.groupValues[2]}"
        }
        Regex("^Vitesse \\((.*)\\)$").matchEntire(value)?.let { match ->
            return if (isArabic) "السرعة (${match.groupValues[1]})" else "Speed (${match.groupValues[1]})"
        }
        Regex("^(\\d+)h (\\d+)m$").matchEntire(value)?.let { match ->
            return if (isArabic) "${match.groupValues[1]} س ${match.groupValues[2]} د" else "${match.groupValues[1]}h ${match.groupValues[2]}m"
        }
        Regex("^(\\d+)m$").matchEntire(value)?.let { match ->
            return if (isArabic) "${match.groupValues[1]} د" else "${match.groupValues[1]}m"
        }
        Regex("^(\\d+) min$").matchEntire(value)?.let { match ->
            return if (isArabic) "${match.groupValues[1]} دقيقة" else "${match.groupValues[1]} min"
        }

        prefix("Erreur : ", "Error: ", "خطأ: ", true)?.let { return it }
        prefix("Lecture impossible : ", "Playback unavailable: ", "تعذر التشغيل: ", true)?.let { return it }
        prefix("Format de flux : ", "Stream format: ", "صيغة البث: ", true)?.let { return it }
        prefix("Thème : ", "Theme: ", "المظهر: ", true)?.let { return it }
        prefix("Accent : ", "Accent: ", "اللون المميز: ", true)?.let { return it }
        prefix("Affichage : ", "Display: ", "العرض: ", true)?.let { return it }
        prefix("Taille : ", "Size: ", "الحجم: ", true)?.let { return it }
        prefix("Densité : ", "Density: ", "الكثافة: ", true)?.let { return it }
        prefix("Texte : ", "Text: ", "النص: ", true)?.let { return it }
        prefix("Apparence : ", "Appearance: ", "المظهر: ", true)?.let { return it }
        prefix("Profil : ", "Profile: ", "الملف: ")?.let { return it }
        prefix("Lecteur par défaut : ", "Default player: ", "المشغل الافتراضي: ")?.let { return it }
        prefix("Numéro : ", "Number: ", "الرقم: ")?.let { return it }
        prefix("Maintenant: ", "Now: ", "الآن: ")?.let { return it }
        prefix("Suivant: ", "Next: ", "التالي: ")?.let { return it }
        prefix("▶ Reprise à ", "▶ Resume at ", "▶ استئناف عند ")?.let { return it }
        prefix("▶  Reprendre (", "▶  Resume (", "▶  متابعة (")?.let { return it }
        prefix("Guide internet inaccessible (", "Internet guide unavailable (", "تعذر الوصول إلى دليل الإنترنت (")?.let { return it }
        prefix("erreur réseau (", "network error (", "خطأ في الشبكة (")?.let { return it }
        prefix("erreur (", "error (", "خطأ (")?.let { return it }
        prefix("Chaîne ", "Channel ", "قناة ")?.let { return it }
        prefix("Saison ", "Season ", "الموسم ")?.let { return it }
        prefix("Rappel : ", "Reminder: ", "تذكير: ")?.let { return it }
        prefix("Commence à ", "Starts at ", "يبدأ عند ")?.let { return it }
        prefix("Supprimer le profil ", "Delete profile ", "حذف الملف ")?.let { return it }
        prefix("PIN du profil ", "Profile PIN ", "الرقم السري للملف ")?.let { return it }
        return value
    }

    private val english = mapOf(
        "TV en direct" to "Live TV",
        "Films" to "Movies",
        "Séries" to "Series",
        "Recherche globale" to "Global search",
        "Menu" to "Menu",
        "Le flux, sans friction." to "Stream without friction.",
        "Diffusion non disponible sur cet appareil" to "Cast is not available on this device",
        "Lecture impossible : lien vide" to "Playback unavailable: empty link",
        "Aucun lecteur externe compatible n’est installé" to "No compatible external player is installed",
        "Le lecteur par défaut est indisponible : change-le dans les réglages" to "The default player is unavailable: change it in settings",
        "Impossible d'ouvrir la bande-annonce" to "Unable to open the trailer",
        "NOM" to "NAME",
        "Serveur (http://adresse:port)" to "Server (http://address:port)",
        "Nom d'utilisateur" to "Username",
        "Mot de passe" to "Password",
        "Se connecter" to "Sign in",
        "Importer une playlist M3U / EPG" to "Import an M3U / EPG playlist",
        "Appareil" to "Device",
        "📱 Mobile" to "📱 Mobile",
        "📺 TV" to "📺 TV",
        "Connexion" to "Connection",
        "Connexion..." to "Connecting...",
        "Playlist M3U locale" to "Local M3U playlist",
        "Playlist M3U locale + guide EPG" to "Local M3U playlist + EPG guide",
        "✓ Actif" to "✓ Active",
        "Aucun compte enregistré" to "No saved account",
        "+ Ajouter un compte" to "+ Add account",
        "Comptes" to "Accounts",
        "PIN" to "PIN",
        "Valider" to "Validate",
        "Annuler" to "Cancel",
        "PIN incorrect" to "Incorrect PIN",
        "Nom du profil" to "Profile name",
        "PIN parental (requis en mode enfant)" to "Parental PIN (required in kids mode)",
        "Mode enfant : TV en direct et favoris uniquement" to "Kids mode: live TV and favorites only",
        "Nouveau profil" to "New profile",
        "Modifier le profil" to "Edit profile",
        "Enregistrer" to "Save",
        "Donnez un nom au profil" to "Enter a profile name",
        "Le mode enfant nécessite un PIN parental" to "Kids mode requires a parental PIN",
        "Profil enregistré" to "Profile saved",
        "Ses favoris seront supprimés." to "Its favorites will be deleted.",
        "Supprimer" to "Delete",
        "Profil supprimé" to "Profile deleted",
        "Profils" to "Profiles",
        "✓ Profil actif" to "✓ Active profile",
        "Enfant : TV en direct et favoris uniquement" to "Kids: live TV and favorites only",
        "Protégé par PIN" to "PIN protected",
        "Sans restriction" to "No restrictions",
        "+ Ajouter un profil" to "+ Add profile",
        "Remplissez le serveur, l'utilisateur et le mot de passe" to "Enter the server, username and password",
        "Identifiants refusés ou compte expiré" to "Credentials rejected or account expired",
        "Fichier playlist introuvable" to "Playlist file not found",
        "Playlist M3U vide ou invalide" to "Empty or invalid M3U playlist",
        "Impossible de lire ce fichier" to "Unable to read this file",
        "Playlist importée sans guide EPG" to "Playlist imported without EPG guide",
        "Impossible d'écrire le fichier" to "Unable to write the file",
        "Sauvegarde exportée" to "Backup exported",
        "export impossible" to "export failed",
        "Fichier illisible" to "Unreadable file",
        "Sauvegarde importée" to "Backup imported",
        "import impossible" to "import failed",
        "Playlist introuvable" to "Playlist not found",
        "Nuvex IPTV" to "Nuvex IPTV",
        "Fermer le menu" to "Close menu",
        "COMPTE" to "ACCOUNT",
        "Comptes IPTV" to "IPTV accounts",
        "Gérer les sources" to "Manage sources",
        "Profils et contrôle parental" to "Profiles and parental control",
        "APPLICATION" to "APPLICATION",
        "Réglages" to "Settings",
        "Thème et affichage" to "Theme and display",
        "Choix du lecteur" to "Player choice",
        "Format de flux" to "Stream format",
        "RATTRAPER" to "CATCH-UP",
        "Catégories, chaînes puis programmes passés" to "Categories, channels then past programs",
        "Déconnexion" to "Sign out",
        "Chaîne, film, série…" to "Channel, movie, series…",
        "Tapez au moins 2 caractères" to "Type at least 2 characters",
        "Recherche en cours..." to "Searching...",
        "Résultats partiels…" to "Partial results…",
        "Recherche..." to "Search...",
        "Aucun lecteur choisi" to "No player selected",
        "Impossible d’ouvrir le Play Store" to "Unable to open Play Store",
        "Format utilisé pour les chaînes Xtream Codes" to "Format used for Xtream Codes channels",
        "Flux MPEG-TS" to "MPEG-TS stream",
        "Flux HLS" to "HLS stream",
        "Fermer le format de flux" to "Close stream format",
        "Choisi pour toutes les lectures" to "Chosen for all playback",
        "LECTEUR PAR DÉFAUT" to "DEFAULT PLAYER",
        "LECTEURS DISPONIBLES" to "AVAILABLE PLAYERS",
        "Lecteur intégré" to "Built-in player",
        "Application externe" to "External app",
        "AJOUTER" to "ADD",
        "Ajouter un lecteur" to "Add a player",
        "Rechercher une application vidéo sur le Play Store" to "Find a video app on Play Store",
        "Fermer le choix du lecteur" to "Close player choice",
        "Océan" to "Ocean",
        "Soleil" to "Sunset",
        "Forêt" to "Forest",
        "Noir" to "Black",
        "Violet" to "Violet",
        "Rubis" to "Ruby",
        "Auto" to "Auto",
        "Cyan" to "Cyan",
        "Bleu" to "Blue",
        "Vert" to "Green",
        "Orange" to "Orange",
        "Rose" to "Pink",
        "Or" to "Gold",
        "Accent : couleur du thème" to "Accent: theme color",
        "Affichage Films/Séries" to "Movies/Series display",
        "Grille" to "Grid",
        "Liste" to "List",
        "Affichage : grille" to "Display: grid",
        "Affichage : liste" to "Display: list",
        "Taille des vignettes" to "Thumbnail size",
        "Petite" to "Small",
        "Moyenne" to "Medium",
        "Grande" to "Large",
        "Densité" to "Density",
        "Normale" to "Normal",
        "Compacte" to "Compact",
        "Densité : normale" to "Density: normal",
        "Densité : compacte" to "Density: compact",
        "Taille du texte" to "Text size",
        "Très grande" to "Very large",
        "Apparence" to "Appearance",
        "Sombre" to "Dark",
        "Clair" to "Light",
        "Économiser les données (réseau mobile)" to "Save data (mobile network)",
        "Économie de données activée" to "Data saver enabled",
        "Économie de données désactivée" to "Data saver disabled",
        "Exporter une sauvegarde" to "Export a backup",
        "Importer une sauvegarde" to "Import a backup",
        "Personnalise Nuvex" to "Customize Nuvex",
        "Thème de couleurs" to "Color theme",
        "Couleur d'accent" to "Accent color",
        "Sauvegarde : comptes, profils, favoris et historique. Les playlists M3U sont à réimporter. L'import remplace les données actuelles." to "Backup: accounts, profiles, favorites and history. M3U playlists must be imported again. Import replaces current data.",
        "Fermer les réglages" to "Close settings",
        "Cette emission a déjà commencé" to "This program has already started",
        "Rappel annulé" to "Reminder cancelled",
        "Rattrapage indisponible pour cette chaîne" to "Catch-up unavailable for this channel",
        "Recherche d’un rattrapage..." to "Looking for a catch-up...",
        "Rattrapage indisponible pour ce programme" to "Catch-up unavailable for this program",
        "Aucune chaîne dans cette catégorie" to "No channels in this category",
        "Aucune catégorie trouvée" to "No category found",
        "Fermer le rattrapage" to "Close catch-up",
        "Rechercher une catégorie" to "Search for a category",
        "Nom de la catégorie" to "Category name",
        "Rechercher" to "Search",
        "Filtrer" to "Filter",
        "Options du rattrapage" to "Catch-up options",
        "Rattrapage" to "Catch-up",
        "Actualiser" to "Refresh",
        "Fermer" to "Close",
        "Chargement des catégories..." to "Loading categories...",
        "Impossible de charger les chaînes" to "Unable to load channels",
        "Aucune chaîne disponible" to "No channels available",
        "Sans catégorie" to "Uncategorized",
        "Tout" to "All",
        "Guide TV" to "TV guide",
        "Choisir une chaîne" to "Choose a channel",
        "Aucun programme disponible pour cette chaîne" to "No program available for this channel",
        "Aujourd'hui" to "Today",
        "Demain" to "Tomorrow",
        "Chargement des programmes à rattraper..." to "Loading catch-up programs...",
        "Chargement du guide..." to "Loading guide...",
        "Chaîne" to "Channel",
        "Chargement..." to "Loading...",
        "Chaînes indisponibles : ouvre d’abord la TV en direct" to "Channels unavailable: open live TV first",
        "SON" to "SOUND",
        "MUET" to "MUTED",
        "Fermer le multi-écrans" to "Close multi-screen",
        "Multi-écrans" to "Multi-screen",
        "Mode enfant : ajoutez un PIN parental à ce profil" to "Kids mode: add a parental PIN to this profile",
        "Code parental requis" to "Parental code required",
        "Films et séries : disponibles avec un compte Xtream Codes" to "Movies and series: available with an Xtream Codes account",
        "⭐ Favoris" to "⭐ Favorites",
        "🕒 Récents" to "🕒 Recent",
        "Rechercher..." to "Search...",
        "Liste des chaînes" to "Channel list",
        "Format d’affichage" to "Aspect ratio",
        "Aspect Ratio" to "Aspect ratio",
        "Programme TV" to "TV program",
        "Aucun programme trouvé" to "No program found",
        "Programme indisponible pour cette chaîne" to "Program unavailable for this channel",
        "Chargement du programme..." to "Loading program...",
        "Sélectionnez une chaîne pour voir son programme" to "Select a channel to see its program",
        "Aucun favori : touchez l'étoile ☆ sur un élément" to "No favorites: tap the ☆ star on an item",
        "Aucun élément récent pour l'instant" to "No recent items yet",
        "Numéro de chaîne invalide" to "Invalid channel number",
        "CATÉGORIES" to "CATEGORIES",
        "CHAÎNES" to "CHANNELS",
        "Numéro de chaîne" to "Channel number",
        "Aller à la chaîne" to "Go to channel",
        "OK" to "OK",
        "Couper le son" to "Mute",
        "Appuyez encore pour quitter" to "Press again to exit",
        "Picture-in-picture non disponible sur cet appareil" to "Picture-in-picture is not available on this device",
        "Écran verrouillé" to "Screen locked",
        "Ajusté" to "Fit",
        "Étiré" to "Fill",
        "Recadré" to "Crop",
        "Multi écran" to "Multi-screen",
        "Dirigé par" to "Directed by",
        "Date de sortie" to "Release date",
        "Durée" to "Duration",
        "Genre" to "Genre",
        "Distribution" to "Cast",
        "▶  Bande-annonce" to "▶  Trailer",
        "Épisodes" to "Episodes",
        "▶  Lire" to "▶  Play",
        "Aucun épisode" to "No episodes",
        "▶  Reprendre" to "▶  Resume",
        "Épisode marqué comme vu" to "Episode marked as watched",
        "Épisode marqué comme non vu" to "Episode marked as unwatched",
        "Ajouté aux favoris" to "Added to favorites",
        "Retiré des favoris" to "Removed from favorites",
        "Chaîne introuvable pour le rattrapage" to "Channel not found for catch-up",
        "serveur introuvable, vérifiez l'adresse" to "server not found, check the address",
        "serveur injoignable, vérifiez l'adresse et le port" to "server unreachable, check the address and port",
        "le serveur met trop de temps à répondre" to "the server is taking too long to respond",
        "serveur introuvable (404), vérifiez l'adresse du serveur" to "server not found (404), check the server address",
        "réponse du serveur invalide, vérifiez l'adresse et les identifiants" to "invalid server response, check the address and credentials",
        "accès refusé (403), vérifiez les identifiants" to "access denied (403), check the credentials",
        "identifiants refusés (401)" to "credentials rejected (401)",
        "Fichier de sauvegarde invalide" to "Invalid backup file",
        "Sauvegarde vide ou incomplète" to "Empty or incomplete backup",
        "Aucune piste disponible pour le moment" to "No track available right now",
        "LANGUE AUDIO" to "AUDIO LANGUAGE",
        "SOUS-TITRES" to "SUBTITLES",
        "Aucun sous-titre disponible pour cette vidéo" to "No subtitles available for this video",
        "Désactivés" to "Disabled",
        "Stéréo" to "Stereo",
        "Rappel programme" to "Program reminder",
        "Rappels programmes" to "Program reminders",
        "L'émission commence bientôt" to "The program starts soon",
        "Nuvex — Favoris TV" to "Nuvex — TV favorites",
        "Ouvrir Nuvex" to "Open Nuvex",
        "Principal" to "Main",
        "Langue" to "Language",
        "Choisissez d’abord une chaîne" to "Choose a channel first",
        "Choisissez une chaîne pour voir son guide" to "Choose a channel to see its guide",
        "Maintenant: Aucun programme trouvé" to "Now: No program found",
        "Suivant: Aucun programme trouvé" to "Next: No program found",
        "Sans groupe" to "Ungrouped",
        "Épisode" to "Episode",
        "Film" to "Movie",
        "Série" to "Series",
        "TV" to "TV",
        "Expiration" to "Expiration",
        "Expiration inconnue" to "Expiration unknown",
        "Jamais" to "Never",
        "Actualiser les catalogues" to "Refresh catalogs",
        "Chaînes, films et séries" to "Channels, movies and series",
        "Actualisation des catalogues..." to "Refreshing catalogs...",
        "Catalogues actualisés" to "Catalogs refreshed",
        "Actualisation déjà en cours" to "Refresh already in progress",
        "Nombre d’écrans" to "Number of screens"
    )

    private val arabic = mapOf(
        "TV en direct" to "التلفزيون مباشر",
        "Films" to "الأفلام",
        "Séries" to "المسلسلات",
        "Recherche globale" to "البحث العام",
        "Menu" to "القائمة",
        "Le flux, sans friction." to "بث سلِس دون تعقيد.",
        "Diffusion non disponible sur cet appareil" to "البث غير متاح على هذا الجهاز",
        "Lecture impossible : lien vide" to "تعذر التشغيل: الرابط فارغ",
        "Aucun lecteur externe compatible n’est installé" to "لا يوجد مشغل خارجي متوافق مثبّت",
        "Le lecteur par défaut est indisponible : change-le dans les réglages" to "المشغل الافتراضي غير متاح: غيّره من الإعدادات",
        "Impossible d'ouvrir la bande-annonce" to "تعذر فتح المقطع الدعائي",
        "NOM" to "الاسم",
        "Serveur (http://adresse:port)" to "الخادم (http://العنوان:المنفذ)",
        "Nom d'utilisateur" to "اسم المستخدم",
        "Mot de passe" to "كلمة المرور",
        "Se connecter" to "تسجيل الدخول",
        "Importer une playlist M3U / EPG" to "استيراد قائمة M3U / EPG",
        "Appareil" to "الجهاز",
        "📱 Mobile" to "📱 جوال",
        "📺 TV" to "📺 تلفزيون",
        "Connexion" to "الاتصال",
        "Connexion..." to "جارٍ الاتصال...",
        "Playlist M3U locale" to "قائمة M3U محلية",
        "Playlist M3U locale + guide EPG" to "قائمة M3U محلية + دليل EPG",
        "✓ Actif" to "✓ نشط",
        "Aucun compte enregistré" to "لا توجد حسابات محفوظة",
        "+ Ajouter un compte" to "+ إضافة حساب",
        "Comptes" to "الحسابات",
        "PIN" to "الرقم السري",
        "Valider" to "تأكيد",
        "Annuler" to "إلغاء",
        "PIN incorrect" to "الرقم السري غير صحيح",
        "Nom du profil" to "اسم الملف",
        "PIN parental (requis en mode enfant)" to "الرقم السري للأهل (مطلوب في وضع الأطفال)",
        "Mode enfant : TV en direct et favoris uniquement" to "وضع الأطفال: التلفزيون المباشر والمفضلة فقط",
        "Nouveau profil" to "ملف جديد",
        "Modifier le profil" to "تعديل الملف",
        "Enregistrer" to "حفظ",
        "Donnez un nom au profil" to "أدخل اسم الملف",
        "Le mode enfant nécessite un PIN parental" to "وضع الأطفال يتطلب رقماً سرياً للأهل",
        "Profil enregistré" to "تم حفظ الملف",
        "Ses favoris seront supprimés." to "سيتم حذف مفضلاته.",
        "Supprimer" to "حذف",
        "Profil supprimé" to "تم حذف الملف",
        "Profils" to "الملفات",
        "✓ Profil actif" to "✓ الملف النشط",
        "Enfant : TV en direct et favoris uniquement" to "الأطفال: التلفزيون المباشر والمفضلة فقط",
        "Protégé par PIN" to "محمي بالرقم السري",
        "Sans restriction" to "دون قيود",
        "+ Ajouter un profil" to "+ إضافة ملف",
        "Remplissez le serveur, l'utilisateur et le mot de passe" to "أدخل الخادم واسم المستخدم وكلمة المرور",
        "Identifiants refusés ou compte expiré" to "بيانات الاعتماد مرفوضة أو الحساب منتهي",
        "Fichier playlist introuvable" to "ملف القائمة غير موجود",
        "Playlist M3U vide ou invalide" to "قائمة M3U فارغة أو غير صالحة",
        "Impossible de lire ce fichier" to "تعذر قراءة هذا الملف",
        "Playlist importée sans guide EPG" to "تم استيراد القائمة دون دليل EPG",
        "Impossible d'écrire le fichier" to "تعذر كتابة الملف",
        "Sauvegarde exportée" to "تم تصدير النسخة الاحتياطية",
        "export impossible" to "تعذر التصدير",
        "Fichier illisible" to "الملف غير قابل للقراءة",
        "Sauvegarde importée" to "تم استيراد النسخة الاحتياطية",
        "import impossible" to "تعذر الاستيراد",
        "Playlist introuvable" to "القائمة غير موجودة",
        "Nuvex IPTV" to "Nuvex IPTV",
        "Fermer le menu" to "إغلاق القائمة",
        "COMPTE" to "الحساب",
        "Comptes IPTV" to "حسابات IPTV",
        "Gérer les sources" to "إدارة المصادر",
        "Profils et contrôle parental" to "الملفات والرقابة الأبوية",
        "APPLICATION" to "التطبيق",
        "Réglages" to "الإعدادات",
        "Thème et affichage" to "المظهر والعرض",
        "Choix du lecteur" to "اختيار المشغل",
        "Format de flux" to "صيغة البث",
        "RATTRAPER" to "البرامج الفائتة",
        "Catégories, chaînes puis programmes passés" to "التصنيفات ثم القنوات ثم البرامج الفائتة",
        "Déconnexion" to "تسجيل الخروج",
        "Chaîne, film, série…" to "قناة، فيلم، مسلسل…",
        "Tapez au moins 2 caractères" to "اكتب حرفين على الأقل",
        "Recherche en cours..." to "جارٍ البحث...",
        "Résultats partiels…" to "نتائج جزئية…",
        "Recherche..." to "بحث...",
        "Aucun lecteur choisi" to "لم يتم اختيار مشغل",
        "Impossible d’ouvrir le Play Store" to "تعذر فتح متجر Play",
        "Format utilisé pour les chaînes Xtream Codes" to "الصيغة المستخدمة لقنوات Xtream Codes",
        "Flux MPEG-TS" to "بث MPEG-TS",
        "Flux HLS" to "بث HLS",
        "Fermer le format de flux" to "إغلاق صيغة البث",
        "Choisi pour toutes les lectures" to "مختار لجميع عمليات التشغيل",
        "LECTEUR PAR DÉFAUT" to "المشغل الافتراضي",
        "LECTEURS DISPONIBLES" to "المشغلات المتاحة",
        "Lecteur intégré" to "المشغل المدمج",
        "Application externe" to "تطبيق خارجي",
        "AJOUTER" to "إضافة",
        "Ajouter un lecteur" to "إضافة مشغل",
        "Rechercher une application vidéo sur le Play Store" to "البحث عن تطبيق فيديو في متجر Play",
        "Fermer le choix du lecteur" to "إغلاق اختيار المشغل",
        "Océan" to "المحيط",
        "Soleil" to "الغروب",
        "Forêt" to "الغابة",
        "Noir" to "الأسود",
        "Violet" to "البنفسجي",
        "Rubis" to "الياقوت",
        "Auto" to "تلقائي",
        "Cyan" to "سماوي",
        "Bleu" to "أزرق",
        "Vert" to "أخضر",
        "Orange" to "برتقالي",
        "Rose" to "وردي",
        "Or" to "ذهبي",
        "Accent : couleur du thème" to "اللون المميز: لون المظهر",
        "Affichage Films/Séries" to "عرض الأفلام والمسلسلات",
        "Grille" to "شبكة",
        "Liste" to "قائمة",
        "Affichage : grille" to "العرض: شبكة",
        "Affichage : liste" to "العرض: قائمة",
        "Taille des vignettes" to "حجم الصور المصغرة",
        "Petite" to "صغيرة",
        "Moyenne" to "متوسطة",
        "Grande" to "كبيرة",
        "Densité" to "الكثافة",
        "Normale" to "طبيعية",
        "Compacte" to "مضغوطة",
        "Densité : normale" to "الكثافة: طبيعية",
        "Densité : compacte" to "الكثافة: مضغوطة",
        "Taille du texte" to "حجم النص",
        "Très grande" to "كبيرة جداً",
        "Apparence" to "المظهر",
        "Sombre" to "داكن",
        "Clair" to "فاتح",
        "Économiser les données (réseau mobile)" to "توفير البيانات (شبكة الجوال)",
        "Économie de données activée" to "تم تفعيل توفير البيانات",
        "Économie de données désactivée" to "تم إيقاف توفير البيانات",
        "Exporter une sauvegarde" to "تصدير نسخة احتياطية",
        "Importer une sauvegarde" to "استيراد نسخة احتياطية",
        "Personnalise Nuvex" to "خصص Nuvex",
        "Thème de couleurs" to "مظهر الألوان",
        "Couleur d'accent" to "اللون المميز",
        "Sauvegarde : comptes, profils, favoris et historique. Les playlists M3U sont à réimporter. L'import remplace les données actuelles." to "نسخة احتياطية: الحسابات والملفات والمفضلة والسجل. يجب إعادة استيراد قوائم M3U. الاستيراد يستبدل البيانات الحالية.",
        "Fermer les réglages" to "إغلاق الإعدادات",
        "Cette emission a déjà commencé" to "بدأ هذا البرنامج بالفعل",
        "Rappel annulé" to "تم إلغاء التذكير",
        "Rattrapage indisponible pour cette chaîne" to "البرامج الفائتة غير متاحة لهذه القناة",
        "Recherche d’un rattrapage..." to "جارٍ البحث عن برنامج فائت...",
        "Rattrapage indisponible pour ce programme" to "البرنامج الفائت غير متاح",
        "Aucune chaîne dans cette catégorie" to "لا توجد قنوات في هذا التصنيف",
        "Aucune catégorie trouvée" to "لم يتم العثور على تصنيف",
        "Fermer le rattrapage" to "إغلاق البرامج الفائتة",
        "Rechercher une catégorie" to "البحث عن تصنيف",
        "Nom de la catégorie" to "اسم التصنيف",
        "Rechercher" to "بحث",
        "Filtrer" to "تصفية",
        "Options du rattrapage" to "خيارات البرامج الفائتة",
        "Rattrapage" to "برنامج فائت",
        "Actualiser" to "تحديث",
        "Fermer" to "إغلاق",
        "Chargement des catégories..." to "جارٍ تحميل التصنيفات...",
        "Impossible de charger les chaînes" to "تعذر تحميل القنوات",
        "Aucune chaîne disponible" to "لا توجد قنوات متاحة",
        "Sans catégorie" to "بدون تصنيف",
        "Tout" to "الكل",
        "Guide TV" to "دليل التلفزيون",
        "Choisir une chaîne" to "اختر قناة",
        "Aucun programme disponible pour cette chaîne" to "لا يوجد برنامج متاح لهذه القناة",
        "Aujourd'hui" to "اليوم",
        "Demain" to "غداً",
        "Chargement des programmes à rattraper..." to "جارٍ تحميل البرامج الفائتة...",
        "Chargement du guide..." to "جارٍ تحميل الدليل...",
        "Chaîne" to "قناة",
        "Chargement..." to "جارٍ التحميل...",
        "Chaînes indisponibles : ouvre d’abord la TV en direct" to "القنوات غير متاحة: افتح التلفزيون المباشر أولاً",
        "SON" to "الصوت",
        "MUET" to "صامت",
        "Fermer le multi-écrans" to "إغلاق الشاشات المتعددة",
        "Multi-écrans" to "شاشات متعددة",
        "Mode enfant : ajoutez un PIN parental à ce profil" to "وضع الأطفال: أضف رقماً سرياً للأهل إلى هذا الملف",
        "Code parental requis" to "الرمز الأبوي مطلوب",
        "Films et séries : disponibles avec un compte Xtream Codes" to "الأفلام والمسلسلات: متاحة مع حساب Xtream Codes",
        "⭐ Favoris" to "⭐ المفضلة",
        "🕒 Récents" to "🕒 الحديثة",
        "Rechercher..." to "بحث...",
        "Liste des chaînes" to "قائمة القنوات",
        "Format d’affichage" to "نسبة العرض",
        "Aspect Ratio" to "نسبة العرض",
        "Programme TV" to "البرنامج التلفزيوني",
        "Aucun programme trouvé" to "لم يتم العثور على برنامج",
        "Programme indisponible pour cette chaîne" to "البرنامج غير متاح لهذه القناة",
        "Chargement du programme..." to "جارٍ تحميل البرنامج...",
        "Sélectionnez une chaîne pour voir son programme" to "اختر قناة لعرض برنامجها",
        "Aucun favori : touchez l'étoile ☆ sur un élément" to "لا مفضلة: اضغط نجمة ☆ على عنصر",
        "Aucun élément récent pour l'instant" to "لا عناصر حديثة حتى الآن",
        "Numéro de chaîne invalide" to "رقم القناة غير صالح",
        "CATÉGORIES" to "التصنيفات",
        "CHAÎNES" to "القنوات",
        "Numéro de chaîne" to "رقم القناة",
        "Aller à la chaîne" to "الانتقال إلى قناة",
        "OK" to "موافق",
        "Couper le son" to "كتم الصوت",
        "Appuyez encore pour quitter" to "اضغط مرة أخرى للخروج",
        "Picture-in-picture non disponible sur cet appareil" to "صورة داخل صورة غير متاحة على هذا الجهاز",
        "Écran verrouillé" to "الشاشة مقفلة",
        "Ajusté" to "ملائم",
        "Étiré" to "مملوء",
        "Recadré" to "مقتطع",
        "Multi écran" to "شاشة متعددة",
        "Dirigé par" to "إخراج",
        "Date de sortie" to "تاريخ الإصدار",
        "Durée" to "المدة",
        "Genre" to "النوع",
        "Distribution" to "طاقم العمل",
        "▶  Bande-annonce" to "▶  المقطع الدعائي",
        "Épisodes" to "الحلقات",
        "▶  Lire" to "▶  تشغيل",
        "Aucun épisode" to "لا حلقات",
        "▶  Reprendre" to "▶  متابعة",
        "Épisode marqué comme vu" to "تم تعليم الحلقة كمشاهدة",
        "Épisode marqué comme non vu" to "تم تعليم الحلقة كغير مشاهدة",
        "Ajouté aux favoris" to "أُضيف إلى المفضلة",
        "Retiré des favoris" to "أُزيل من المفضلة",
        "Chaîne introuvable pour le rattrapage" to "القناة غير موجودة للبرنامج الفائت",
        "serveur introuvable, vérifiez l'adresse" to "الخادم غير موجود، تحقق من العنوان",
        "serveur injoignable, vérifiez l'adresse et le port" to "الخادم غير قابل للوصول، تحقق من العنوان والمنفذ",
        "le serveur met trop de temps à répondre" to "الخادم يستغرق وقتاً طويلاً للرد",
        "serveur introuvable (404), vérifiez l'adresse du serveur" to "الخادم غير موجود (404)، تحقق من عنوانه",
        "réponse du serveur invalide, vérifiez l'adresse et les identifiants" to "رد الخادم غير صالح، تحقق من العنوان وبيانات الاعتماد",
        "accès refusé (403), vérifiez les identifiants" to "تم رفض الوصول (403)، تحقق من بيانات الاعتماد",
        "identifiants refusés (401)" to "بيانات الاعتماد مرفوضة (401)",
        "Fichier de sauvegarde invalide" to "ملف النسخة الاحتياطية غير صالح",
        "Sauvegarde vide ou incomplète" to "النسخة الاحتياطية فارغة أو غير مكتملة",
        "Aucune piste disponible pour le moment" to "لا مسار متاح حالياً",
        "LANGUE AUDIO" to "لغة الصوت",
        "SOUS-TITRES" to "الترجمات",
        "Aucun sous-titre disponible pour cette vidéo" to "لا ترجمات متاحة لهذا الفيديو",
        "Désactivés" to "معطلة",
        "Stéréo" to "ستيريو",
        "Rappel programme" to "تذكير البرنامج",
        "Rappels programmes" to "تذكيرات البرامج",
        "L'émission commence bientôt" to "البرنامج يبدأ قريباً",
        "Nuvex — Favoris TV" to "Nuvex — المفضلة التلفزيونية",
        "Ouvrir Nuvex" to "فتح Nuvex",
        "Principal" to "رئيسي",
        "Langue" to "اللغة",
        "Choisissez d’abord une chaîne" to "اختر قناة أولاً",
        "Choisissez une chaîne pour voir son guide" to "اختر قناة لعرض دليلها",
        "Maintenant: Aucun programme trouvé" to "الآن: لا يوجد برنامج",
        "Suivant: Aucun programme trouvé" to "التالي: لا يوجد برنامج",
        "Sans groupe" to "بدون مجموعة",
        "Épisode" to "حلقة",
        "Film" to "فيلم",
        "Série" to "مسلسل",
        "TV" to "تلفزيون",
        "Expiration" to "تاريخ الانتهاء",
        "Expiration inconnue" to "تاريخ الانتهاء غير معروف",
        "Jamais" to "دون expiration",
        "Actualiser les catalogues" to "تحديث قوائم المحتوى",
        "Chaînes, films et séries" to "القنوات والأفلام والمسلسلات",
        "Actualisation des catalogues..." to "جارٍ تحديث قوائم المحتوى...",
        "Catalogues actualisés" to "تم تحديث قوائم المحتوى",
        "Actualisation déjà en cours" to "التحديث جارٍ بالفعل",
        "Nombre d’écrans" to "عدد الشاشات"
    )
}
