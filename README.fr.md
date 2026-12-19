[🇬🇧 English](README.md) | [🇫🇷 Français](README.fr.md)

<div align="center">

<img src="app/src/main/ic_launcher-playstore.png" alt="Icône de l'application Mora" width="130">

# Mora Widget

**Ta coéquipière de poche, directement sur ton écran d'accueil Android — propulsée par Gemini.**

[![Release](https://img.shields.io/badge/Release-v1.0-289DCC?style=for-the-badge&labelColor=11151C)](https://github.com/Jessy-JNKZ/MoraWidget/releases/latest)
[![Plateforme](https://img.shields.io/badge/Plateforme-Android%208.0%2B-3DDC84?style=for-the-badge&labelColor=11151C&logo=android&logoColor=white)](https://github.com/Jessy-JNKZ/MoraWidget)
[![Kotlin](https://img.shields.io/badge/Langage-Kotlin-7F52FF?style=for-the-badge&labelColor=11151C&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Gemini](https://img.shields.io/badge/IA-API%20Gemini-4285F4?style=for-the-badge&labelColor=11151C)](https://ai.google.dev/)

[📥 Télécharger l'APK](https://github.com/Jessy-JNKZ/MoraWidget/releases/latest)

</div>

**Mora** est une assistante virtuelle qui vit sur ton écran d'accueil : un **widget natif** interactif (`RemoteViews`) et une **application compagnon** (WebView) pour les échanges plus longs. Pose ta question sans rien ouvrir — elle t'appelle *Commander*.

---

## 📸 Aperçu

<table>
  <tr>
    <td align="center" width="50%"><img src="screenshots/widget-idle.jpg" alt="Widget au repos : Mora centrée avec un fondu radial"><br><sub><b>Repos</b> — Mora en grand format</sub></td>
    <td align="center" width="50%"><img src="screenshots/widget-thinking.jpg" alt="Widget en réflexion : anneau de chargement autour de Mora pendant la requête"><br><sub><b>Réflexion</b> — anneau autour de l'avatar</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="screenshots/widget-split.jpg" alt="Widget en mode Split : Mora à gauche, bulles de tchat à droite"><br><sub><b>Split</b> — Mora et la conversation</sub></td>
    <td align="center"><img src="screenshots/widget-full-text.jpg" alt="Widget en plein texte : bulles sur toute la largeur"><br><sub><b>Plein texte</b> — toute la largeur pour lire</sub></td>
  </tr>
</table>

<table>
  <tr>
    <td align="center" width="50%"><img src="screenshots/app-chat.jpg" alt="Écran de conversation de l'application compagnon" width="300"><br><sub><b>Application</b> — tchat plein écran</sub></td>
    <td align="center" width="50%"><img src="screenshots/app-settings.jpg" alt="Paramètres de l'application : clé API Gemini et personnalité" width="300"><br><sub><b>Paramètres</b> — clé API et personnalité</sub></td>
  </tr>
</table>

---

## 🎭 Les humeurs de Mora

<table>
  <tr>
    <td align="center" width="33%"><img src="app/src/main/assets/mora-repos.webp" alt="Animation de Mora : Repos" width="220"><br><sub><b>Repos</b></sub></td>
    <td align="center" width="33%"><img src="app/src/main/assets/mora-travail.webp" alt="Animation de Mora : Travail" width="220"><br><sub><b>Travail</b></sub></td>
    <td align="center" width="33%"><img src="app/src/main/assets/mora-jeu.webp" alt="Animation de Mora : Jeu" width="220"><br><sub><b>Jeu</b></sub></td>
  </tr>
</table>

---

## ✨ Fonctionnalités clés

- 🪟 **Interface tri-mode**
  - **Repos** : Mora centrée en grand format, **animée**, fondue dans le décor par un fondu radial.
  - **Split** : Mora à gauche, historique de conversation scrollable à droite.
  - **Plein texte** : un clic sur une bulle étend la conversation sur toute la largeur du widget.
- 💬 **Bulles de tchat natives** — `ListView` dans `RemoteViews`, Mora à gauche, toi à droite.
- 🔄 **Transitions automatiques** — l'envoi d'un message fait sortir du repos, environ **30 secondes d'inactivité** y ramènent (`JobScheduler`), et le bouton menu bascule entre les modes.
- ⌨️ **Saisie rapide intégrée** — barre opaque placée juste au-dessus du clavier (`WindowInsetsCompat.Type.ime()`) ; un swipe pour masquer le clavier et la barre se ferme avec lui.
- ⏳ **Animation de réflexion** — anneau (`ProgressBar`) autour de l'avatar pendant l'appel API.
- 🗂️ **Historique partagé** — les 100 derniers messages, identiques dans le widget et l'application, effaçables des deux côtés (deux touches sur la corbeille du widget).
- 🔑 **Ta propre clé** — aucune clé API dans le code source : tu saisis la tienne dans les paramètres. Elle reste sur ton appareil, sans chiffrement, et exclue des sauvegardes.
- 🎞️ **Widget animé** — un `ViewFlipper` joue 5 s d’animation par situation (8 à 10 images/s), sans mise à jour périodique du widget.
- 📐 **Redimensionnable**, avec thèmes clair et sombre et aperçu dans le sélecteur de widgets.
- 🎨 **Personnalisable** — couleurs (sélecteur libre), opacité, vitesse d’animation et une animation par situation, pour le widget et l’application.
- 😊 **Humeurs** — Gemini choisit une émotion avec chaque réponse et Mora joue l’animation correspondante.
- 📥 **Tes propres animations** — import de GIF transparents.
- 🔊 **Voix** — lecture facultative des réponses, avec le choix de la voix Gemini.
- 📎 **Pièces jointes** — appareil photo, photos, PDF, texte, son ou vidéo (10 Mo maximum), visibles dans le widget et l’application.
- 🎤 **Dictée** depuis le widget et l’application.
- 🌍 **Français et anglais**, selon la langue du téléphone.

> Les derniers messages sont envoyés à Gemini comme contexte, et ta personnalité personnalisée s'applique au widget comme à l'application.

---

## 📋 Prérequis

| Quoi | Détail |
| --- | --- |
| Android | 8.0 (API 26) ou plus récent |
| Réseau | Connexion internet |
| Clé API | Une [clé API Gemini](https://aistudio.google.com/apikey) |

---

## 🚀 Installation

1. Télécharge `morawidget.apk` depuis l'onglet [**Releases**](https://github.com/Jessy-JNKZ/MoraWidget/releases) (`v1.0`).
2. Installe l'APK sur ton appareil Android (autorise l'installation depuis cette source si demandé).
3. Ouvre l'application **Mora**, va dans les paramètres (`⚙`) et **enregistre ta clé API Gemini**.
4. Ajoute le widget **Mora** sur ton écran d'accueil.

---

## 🛠 Compilation depuis les sources

Il te faut un **Android Studio** récent avec le **JDK 17+** et la plateforme **Android SDK 37**.

```powershell
git clone https://github.com/Jessy-JNKZ/MoraWidget.git
```

Ouvre le dossier dans Android Studio et laisse Gradle se synchroniser. Puis, pour un APK **debug** :

```powershell
.\gradlew.bat assembleDebug
```

L'APK se trouve dans `app/build/outputs/apk/debug/`.

Pour un APK **release signé** : **Build ▸ Generate Signed App Bundle or APK ▸ APK**, choisis ton keystore, puis la variante `release`.

---

## 🧱 Structure du projet

| Fichier | Rôle |
| --- | --- |
| `app/src/main/java/com/mora/widget/MoraWidget.kt` | `AppWidgetProvider` : modes, tailles, minuteur de repos |
| `app/src/main/java/com/mora/widget/MoraWidgetService.kt` | Construit les bulles de la liste du widget |
| `app/src/main/java/com/mora/widget/InputActivity.kt` | Barre de saisie rapide |
| `app/src/main/java/com/mora/widget/MoraChat.kt` | Envoi d'un message et exécution de la requête |
| `app/src/main/java/com/mora/widget/MoraStore.kt` | Historique, état et paramètres |
| `app/src/main/java/com/mora/widget/Gemini.kt` | Appel à l'API Gemini |
| `tools/build_animations.sh` | Transforme les vidéos sur fond vert de `art/videos/` en animations pour le widget et l’application (Git Bash, ffmpeg + ImageMagick) |
| `app/src/main/java/com/mora/widget/MainActivity.kt` | Application compagnon : WebView et pont JavaScript |
| `app/src/main/assets/index.html` | Interface de tchat et de paramètres de l'application |
| `app/src/main/res/layout/mora_widget.xml` | Mise en page du widget |
| `app/src/main/res/layout/activity_input.xml` | Mise en page de la barre de saisie |

---

## 👤 Auteur

Développé par **Jessy JONKISZ**

- GitHub : [@Jessy-JNKZ](https://github.com/Jessy-JNKZ)
- X : [@JNKZJessy](https://x.com/JNKZJessy)

---

*Projet de fan non officiel, ni affilié à REDMAGIC ou Google, ni approuvé par eux. Le personnage de Mora et ses illustrations appartiennent à leurs ayants droit respectifs.*
