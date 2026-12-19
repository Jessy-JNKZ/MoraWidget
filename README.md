[🇬🇧 English](README.md) | [🇫🇷 Français](README.fr.md)

<div align="center">

<img src="app/src/main/ic_launcher-playstore.png" alt="Mora app icon" width="130">

# Mora Widget

**Your pocket teammate, right on your Android home screen — powered by Gemini.**

[![Release](https://img.shields.io/badge/Release-v1.1-289DCC?style=for-the-badge&labelColor=11151C)](https://github.com/Jessy-JNKZ/MoraWidget/releases/latest)
[![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?style=for-the-badge&labelColor=11151C&logo=android&logoColor=white)](https://github.com/Jessy-JNKZ/MoraWidget)
[![Kotlin](https://img.shields.io/badge/Language-Kotlin-7F52FF?style=for-the-badge&labelColor=11151C&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Gemini](https://img.shields.io/badge/AI-Gemini%20API-4285F4?style=for-the-badge&labelColor=11151C)](https://ai.google.dev/)

[📥 Download the APK](https://github.com/Jessy-JNKZ/MoraWidget/releases/latest)

</div>

**Mora** is a virtual assistant that lives on your home screen: an interactive **native widget** (`RemoteViews`) plus a **companion app** (WebView) for longer chats. Ask her something without opening a thing — she calls you *Commander*.

> The last messages are sent to Gemini as context, and your custom personality applies to both the widget and the app.

---

## 📸 Screenshots

<table>
  <tr>
    <td align="center" width="33%"><img src="screenshots/widget-idle.jpg" alt="Widget at rest: Mora in large format"><br><sub><b>Rest</b> — Mora front and center</sub></td>
    <td align="center" width="33%"><img src="screenshots/widget-waking.jpg" alt="Widget waking up next to the conversation"><br><sub><b>Wake-up</b> — when unfolded</sub></td>
    <td align="center" width="33%"><img src="screenshots/widget-split.jpg" alt="Widget in split mode: Mora on the left, chat bubbles on the right"><br><sub><b>Split</b> — Mora and the conversation</sub></td>
  </tr>
</table>

<table>
  <tr>
    <td align="center" width="50%"><img src="screenshots/app-chat.jpg" alt="Conversation screen of the app" width="300"><br><sub><b>App</b> — full-screen chat</sub></td>
    <td align="center" width="50%"><img src="screenshots/app-settings.jpg" alt="Mora settings: API key, personality and voice" width="300"><br><sub><b>Mora</b> — API key, personality and voice</sub></td>
  </tr>
</table>

<table>
  <tr>
    <td align="center" width="50%"><img src="screenshots/settings-app.jpg" alt="App appearance settings" width="300"><br><sub><b>Appearance</b> — app theme and colors</sub></td>
    <td align="center" width="50%"><img src="screenshots/settings-widget.jpg" alt="Widget settings" width="300"><br><sub><b>Widget</b> — colors and behaviour</sub></td>
  </tr>
</table>

---

## 🎭 Mora's moods

<table>
  <tr>
    <td align="center" width="25%"><img src="app/src/main/assets/mora-repos.webp" alt="Rest" width="180"><br><sub><b>Rest</b><br>Widget folded or idle</sub></td>
    <td align="center" width="25%"><img src="app/src/main/assets/mora-reveil.webp" alt="Waking up" width="180"><br><sub><b>Waking up</b><br>Once, when unfolded</sub></td>
    <td align="center" width="25%"><img src="app/src/main/assets/mora-travail.webp" alt="Thinking" width="180"><br><sub><b>Thinking</b><br>While answering</sub></td>
    <td align="center" width="25%"><img src="app/src/main/assets/mora-neutre.webp" alt="Neutral" width="180"><br><sub><b>Neutral</b><br>Factual answer</sub></td>
  </tr>
  <tr>
    <td align="center" width="25%"><img src="app/src/main/assets/mora-heureuse.webp" alt="Happy" width="180"><br><sub><b>Happy</b><br>Good news, thanks</sub></td>
    <td align="center" width="25%"><img src="app/src/main/assets/mora-en_colere.webp" alt="Angry" width="180"><br><sub><b>Angry</b><br>Indignant answer</sub></td>
    <td align="center" width="25%"><img src="app/src/main/assets/mora-triste.webp" alt="Sad" width="180"><br><sub><b>Sad</b><br>Comfort, apology</sub></td>
    <td align="center" width="25%"><img src="app/src/main/assets/mora-surprise.webp" alt="Surprised" width="180"><br><sub><b>Surprised</b><br>Unexpected news</sub></td>
  </tr>
  <tr>
    <td align="center" width="25%"><img src="app/src/main/assets/mora-jeu.webp" alt="Playful" width="180"><br><sub><b>Playful</b><br>Games, jokes</sub></td>
    <td align="center" width="25%"><img src="app/src/main/assets/mora-creation.webp" alt="Creating" width="180"><br><sub><b>Creating</b><br>Story, poem, ideas</sub></td>
    <td align="center" width="25%"><img src="app/src/main/assets/mora-erreur.webp" alt="Error" width="180"><br><sub><b>Error</b><br>Key, network or API</sub></td>
  </tr>
</table>

---

## ✨ Key Features

- 🪟 **Three display modes**
  - **Idle**: Mora large and centered, **animated**, cut out over the whole widget.
  - **Split**: Mora on the left, scrollable chat history on the right.
  - **Full-Text**: tap any bubble to stretch the conversation across the whole widget.
- 💬 **Native chat bubbles** — a `ListView` inside `RemoteViews`, Mora on the left, you on the right.
- 🔄 **Automatic transitions** — sending a message leaves idle mode, about **30 seconds of inactivity** brings it back (`JobScheduler`), and the menu button switches modes by hand.
- ⌨️ **Quick input** — an opaque input bar placed right above the keyboard (`WindowInsetsCompat.Type.ime()`); swipe the keyboard away and the bar closes with it.
- ⏳ **Thinking animation** — a `ProgressBar` ring around the avatar while the API call runs.
- 🗂️ **Shared history** — the last 100 messages, identical in the widget and the app, erasable from both (tap the widget trash twice).
- 🔑 **Bring your own key** — no API key in the source code: you enter yours in the settings. It is stored on your device, unencrypted, and excluded from backups.
- 🎞️ **Animated widget** — a `ViewFlipper` plays a 5 s loop per situation (8 to 10 fps), with no periodic widget updates.
- 🌅 **Wake-up** — plays once when the widget unfolds, then cross-fades to rest.
- 📐 **Resizable**, with light and dark themes and a preview in the widget picker.
- 🎨 **Customizable** — colors (free picker), opacity, animation speed and one animation per situation, for the widget and the app.
- 😊 **Moods** — Gemini picks an emotion with each answer and Mora plays the matching animation.
- 📥 **Your own animations** — import transparent GIFs.
- 🔊 **Voice** — optional spoken answers with a choice of Gemini voices.
- 📎 **Attachments** — camera, photos, PDF, text, audio or video (10 MB at most), shown in the widget and the app.
- 🎤 **Dictation** from the widget and the app.
- 🌍 **English and French**, following the phone language.

> Each message is sent to Gemini on its own: the history is displayed, but not sent back as context. The custom personality applies to the in-app chat; the widget uses its built-in one.

---

## 📋 Requirements

| What | Detail |
| --- | --- |
| Android | 8.0 (API 26) or newer |
| Network | Internet connection |
| API key | A [Gemini API key](https://aistudio.google.com/apikey) |

---

## 🚀 Installation

1. Download `morawidget.apk` from the [**Releases**](https://github.com/Jessy-JNKZ/MoraWidget/releases) tab (`v1.1`).
2. Install the APK on your Android device (allow installs from this source if asked).
3. Open the **Mora** app, go to settings (`⚙`) and **save your Gemini API key**.
4. Add the **Mora** widget to your home screen.

---

## 🛠 Build from Source

You need a recent **Android Studio** with **JDK 17+** and the **Android SDK 37** platform.

```powershell
git clone https://github.com/Jessy-JNKZ/MoraWidget.git
```

Open the folder in Android Studio and let Gradle sync. Then, for a **debug** APK:

```powershell
.\gradlew.bat assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/`.

For a **signed release** APK: **Build ▸ Generate Signed App Bundle or APK ▸ APK**, pick your keystore, then the `release` variant.

---

## 🧱 Project Structure

| File | Role |
| --- | --- |
| `app/src/main/java/com/mora/widget/MoraWidget.kt` | `AppWidgetProvider`: modes, sizes, idle timer |
| `app/src/main/java/com/mora/widget/MoraWidgetService.kt` | Builds the chat bubbles of the widget list |
| `app/src/main/java/com/mora/widget/InputActivity.kt` | Quick input overlay |
| `app/src/main/java/com/mora/widget/MoraChat.kt` | Sending a message and running the request |
| `app/src/main/java/com/mora/widget/MoraStore.kt` | History, state and settings |
| `app/src/main/java/com/mora/widget/Gemini.kt` | Gemini API call |
| `tools/build_animations.sh` | Turns the green-screen videos of `art/videos/` into widget and app animations (Git Bash, ffmpeg + ImageMagick) |
| `app/src/main/java/com/mora/widget/MainActivity.kt` | Companion app: WebView and JavaScript bridge |
| `app/src/main/assets/index.html` | Chat and settings interface of the app |
| `app/src/main/res/layout/mora_widget.xml` | Widget layout |
| `app/src/main/res/layout/activity_input.xml` | Input overlay layout |

---

## 👤 Author

Developed by **Jessy JONKISZ**

- GitHub: [@Jessy-JNKZ](https://github.com/Jessy-JNKZ)
- X: [@JNKZJessy](https://x.com/JNKZJessy)

---

*Unofficial fan project, not affiliated with or endorsed by REDMAGIC or Google. The Mora character and artwork belong to their respective owners.*
