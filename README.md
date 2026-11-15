# Tittu's Jarvis 2.0 🤖⚡

**Your phone. Your voice. Your JARVIS.** — Iron Man style AI assistant for Android by Tittu Padhiyar.

Bolo aur aapka poora phone control me rahega — apps, calls, messages, torch, brightness, screenshots, lock screen, YouTube... sab kuchh.

---

## ✨ Features

- 🎤 **Always-listening voice engine** — foreground service + SpeechRecognizer loop
- 🗣️ **Speaks back** — TTS replies in Hinglish/English/Hindi
- 🧠 **Multiple FREE AI models** with auto-fallback:
  - Groq (llama-3.3-70b) — free, fastest
  - Google Gemini (2.5 flash) — free tier
  - OpenRouter (`:free` models) — free
- ⚡ **Offline device commands** — internet ke bina bhi kaam karega
- 🖥️ **Iron Man HUD interface** — arc-reactor, rotating rings, waveform, cyan hologram style
- 📱 **Default assistant** — long-press home / power gesture se Jarvis activate
- ♿ **Accessibility powers** — screen par tap, back, home, notifications, screenshots
- 🔐 **Device admin** — voice se phone lock
- 🔁 **Auto-start** — reboot ke baad Jarvis khud start

## 🎙️ Voice Commands (Offline — instant)

| Bolo | Kya hoga |
|---|---|
| "torch on / flashlight off" | Torch control ⚡ |
| "whatsapp kholo / open camera" | App launch |
| "mummy ko call lagao" | Contact se call |
| "papa ko message bata do ki ghar aa raha hoon" | SMS |
| "volume badha / kam / mute" | Volume 🔊 |
| "brightness badha / full" | Brightness |
| "screenshot" | Screenshot 📸 (Pictures/Jarvis folder) |
| "lock karo" | Phone lock 🔒 |
| "go back / home / recents / notifications" | System navigation |
| "battery / time / date" | Quick info |
| "youtube pe lofi songs chalao" | YouTube search 🎵 |
| "music chalao" | Play/pause media |
| "5 baje alarm lagao" | Alarm |
| "10 minute timer" | Timer |
| "wifi settings / bluetooth" | Connectivity panels |
| "google pe jarvis search karo" | Web search |
| "click <text on screen>" | Screen par tap (accessibility) |

Jo offline match nahi hua → **AI models** handle karte hain (aur wo bhi device actions kar sakte hain!).

## 🛠️ Setup (First launch)

App khulti hi **SYSTEM SETUP** panel dikhega — 8 steps:

1. **Microphone** — voice ke liye
2. **Default Assistant** — "Digital assistant app" me Jarvis choose karo
3. **Accessibility Service** — *Tittu's Jarvis Control* enable karo
4. **Device Admin** — lock feature ke liye
5. **Display Over Apps** — HUD overlay
6. **Modify System Settings** — brightness
7. **Calls, SMS & Contacts** — calling/messaging
8. **Battery Optimization Off** — hamesha chalne ke liye

## 🔑 AI API Keys (FREE)

Settings (⚙️) me daalo — koi ek kaafi hai:

| Provider | Key milne ki jagah |
|---|---|
| **Groq** (fastest) | console.groq.com |
| **Gemini** | aistudio.google.com/apikey |
| **OpenRouter** | openrouter.ai/keys |

## 🏗️ Build

```bash
git clone https://github.com/padhiyarparesh777-oss/Tittus-Jarvis.git
cd Tittus-Jarvis
./gradlew assembleDebug   # app/build/outputs/apk/debug/app-debug.apk
```

Requirements: Android SDK 34, JDK 17+

## 📁 Architecture

```
app/src/main/java/com/tittu/jarvis/
├── MainActivity.kt              # HUD screen + setup checklist
├── service/JarvisService.kt     # Voice engine (listen → route → speak) + assistant session + boot
├── assistant/JarvisAccessibilityService.kt   # Jarvis ke haath (screen control)
├── admin/JarvisDeviceAdminReceiver.kt        # Device admin (lock)
├── control/DeviceController.kt  # Har device action (torch, call, sms, volume...)
├── control/CommandRouter.kt     # Offline Hinglish command matching
├── ai/AIEngine.kt               # Groq / Gemini / OpenRouter + action JSON
├── data/JarvisState.kt          # Shared reactive state
└── ui/                          # Iron Man HUD (Compose)
```

## 👤 Author

**Tittu Padhiyar** — [@padhiyarparesh777-oss](https://github.com/padhiyarparesh777-oss)

## 📄 License

MIT — [LICENSE](LICENSE)
