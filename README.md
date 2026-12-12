# Tittu's Jarvis 2.1 🤖⚡

**Your phone. Your voice. Your JARVIS.** — Iron Man Arc-Reactor HUD AI assistant for Android by Tittu Padhiyar.

Bolo ya type karo aur aapka poora phone control me rahega — apps, calls, SMS, WhatsApp, torch, brightness, screenshots, lock screen, alarms, timers, YouTube... sab kuchh.

---

## ✨ Features

- 🖥️ **Upgraded Iron Man Arc-Reactor HUD** — live voice-reactive RMS equalizer, 3 counter-rotating telemetry rings, battery & AI status badges, quick-action command chips, copyable holographic chat cards, and a docked text + voice command bar
- 🎤 **Always-listening voice engine** — foreground service (`RECORD_AUDIO` + notification Stop control) + `SpeechRecognizer` & `TextToSpeech` loop
- 🫧 **Floating HUD Mini Orb** — draggable Arc-Reactor overlay bubble (`SYSTEM_ALERT_WINDOW`) to toggle listening or jump back to the HUD from any app
- 🧠 **Multiple FREE AI models** with rolling multi-turn memory & auto-fallback:
  - Groq (`llama-3.3-70b-versatile`) — free, fastest
  - Google Gemini (`gemini-2.5-flash`) — free tier
  - OpenRouter (`meta-llama/llama-3.3-70b-instruct:free`) — free
- 🔐 **Encrypted API key storage** — Android Keystore AES-256-GCM encryption + masked password inputs + `allowBackup="false"`
- ⚡ **Instant offline Hinglish & English commands** — works without internet
- 📱 **Default digital assistant** — `VoiceInteractionService` + `VoiceInteractionSessionService` for long-press home / power gesture
- ♿ **Accessibility powers** — screen tap, back, home, recents, notifications, screenshots (`Pictures/Jarvis`), and API 28+ lock fallback
- 🔒 **Device admin + Do Not Disturb mute** — voice screen lock and safe silent/mute control

---

## 🎙️ Voice & Text Commands (Offline — instant)

| Command | Action |
|---|---|
| `"torch on"` / `"flashlight off"` | Torch control ⚡ |
| `"whatsapp kholo"` / `"open camera"` / `"yt kholo"` | App launch (with aliases) |
| `"mummy ko call lagao"` / `"call 9876543210"` | Contact or number call |
| `"papa ko message bata do ki ghar aa raha hoon"` | SMS |
| `"whatsapp pe rahul ko message bhejo ki on my way"` | WhatsApp message |
| `"volume badha"` / `"volume kam"` / `"mute karo"` / `"unmute"` | Volume & silent control 🔊 |
| `"brightness badha"` / `"brightness 70%"` / `"brightness full"` | Brightness |
| `"screenshot"` | Screenshot 📸 (`Pictures/Jarvis`) |
| `"lock karo"` | Phone lock 🔒 |
| `"go back"` / `"home screen"` / `"recents"` / `"notifications"` | System navigation |
| `"battery"` / `"time"` / `"aaj ki date"` | Quick telemetry |
| `"youtube pe lofi songs chalao"` | YouTube search 🎵 |
| `"music chalao"` / `"agla gaana"` / `"pichla gaana"` | Media playback controls |
| `"shaam 5:30 baje alarm lagao"` | Alarm |
| `"10 minute timer"` / `"30 second timer"` | Timer (seconds-accurate) |
| `"wifi settings"` / `"bluetooth"` | Connectivity panels |
| `"google pe jarvis search karo"` | Web search |
| `"click <text on screen>"` | Screen tap (accessibility) |

Jo offline match nahi hua → **AI models** multi-turn context ke saath handle karte hain aur device actions bhi trigger kar sakte hain.

---

## 🛠️ Setup (First Launch)

App kholte hi **SYSTEM SETUP** checklist dikhegi — **9 steps**:

1. **Microphone & Alerts** (`RECORD_AUDIO` + `POST_NOTIFICATIONS`)
2. **Default Assistant** (`RoleManager.ROLE_ASSISTANT`)
3. **Accessibility Service** (*Tittu's Jarvis Control*)
4. **Device Admin** (*Tittu's Jarvis Admin*)
5. **Floating HUD Overlay** (`SYSTEM_ALERT_WINDOW`)
6. **Modify System Settings** (`WRITE_SETTINGS`)
7. **Calls, SMS & Contacts** (`CALL_PHONE`, `SEND_SMS`, `READ_CONTACTS`)
8. **Battery Optimization Off**
9. **Do Not Disturb Access** (`ACCESS_NOTIFICATION_POLICY` for Silent mode)

---

## 🏗️ Build & Test

GitHub Actions automatically runs unit tests and builds the debug APK on every push (`.github/workflows/android.yml`).

To build locally with Android SDK 34 and JDK 17+:

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug   # app/build/outputs/apk/debug/app-debug.apk
```

---

## 📁 Architecture

```
app/src/main/java/com/tittu/jarvis/
├── MainActivity.kt                               # HUD screen, typed command dock & 9-step setup state
├── service/JarvisService.kt                      # Voice engine (SpeechRecognizer + TTS) & BootReceiver
├── service/JarvisOverlay.kt                      # Draggable Arc-Reactor floating orb overlay
├── assistant/JarvisAccessibilityService.kt       # Screen tap, navigation, lock fallback & screenshots
├── assistant/JarvisVoiceInteractionService.kt    # Default digital assistant VoiceInteraction services
├── admin/JarvisDeviceAdminReceiver.kt            # Device admin screen lock receiver
├── control/DeviceController.kt                   # Device actions & telemetry
├── control/CommandRouter.kt                      # Offline Hinglish/English router + AI action dispatcher
├── ai/AIEngine.kt                                # Groq / Gemini / OpenRouter + multi-turn memory
├── data/JarvisState.kt                           # Reactive HUD phase, RMS level & log state
├── util/Prefs.kt                                 # AndroidKeyStore AES-256-GCM encrypted preferences
└── ui/                                           # Iron Man HUD, Quick Chips, SetupPanel & SettingsSheet
```

---

## 👤 Author

**Tittu Padhiyar** — [@padhiyarparesh777-oss](https://github.com/padhiyarparesh777-oss)

## 📄 License

MIT — [LICENSE](LICENSE)
