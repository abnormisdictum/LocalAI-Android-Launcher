# LocalAI Launcher

An Android home screen that you talk or type to. It uses your own [LocalAI](https://localai.io) server to understand you, speak, remember and look things up, and it connects to that one server only.

It does not manage the server. For that, use [LocalAI Android](https://github.com/abnormisdictum/LocalAI-Android).

## What it does

- **Talk or type.** Tap the microphone and speak, or type. It notices when you stop talking, and you choose how long a pause may be. Replies are shown and can be spoken, and the conversation can go on without another tap.
- **Wake word.** Pick your own words, such as "Hey Luna", and speak without touching the phone: on the home screen only, or in every app. Off until you turn it on.
- **Phone actions.** Call, send a text, fill in a WhatsApp message, open apps and their shortcuts, set timers and alarms, navigate, play music, search the web, read texts, list missed calls, and change or open phone settings.
- **Notifications.** "Read my notifications", "Reply to Anna: on my way" (WhatsApp too, while her message waits), "Clear my notifications". Only in the edition that also reads texts, and off until you allow it.
- **Calendar.** Ask what is on ("What's on tomorrow?"), or have something added. It uses the calendars that your apps, such as DAVx5, put into Android's shared store; Settings, Calendars, lists them. New events go to the one you choose there; until then it asks.
- **Bubble.** Open an app by voice, and the assistant stays over it as a bubble: it finishes its answer, and you go on talking or tap yes there. Drag it out of the way, or close it. Only once you allow it.
- **Your agent.** Talk to an AI model, or to an agent that you made in LocalAI, with the tools, MCP servers and Knowledge you gave it there. LocalAI decides what the agent may do on the server. On the phone it follows the launcher's rules like any model: calls and messages need your yes, and so does handing it your texts, notifications, missed calls or calendar.
- **Debug log.** Settings has a log of crashes and faults to share when something fails, with a verbose switch. It stays on the phone until you share it.
- **Asks first.** It always asks before it calls, sends, remembers or adds anything to your calendar. Say yes or no, or tap.
- **Translates.** Say "translate...", send a message in another language after seeing both versions, or select text in any app and choose Translate.
- **All apps.** A normal app drawer with search, for when you'd rather not talk: a list, names only, by letter, a grid or a large grid. It updates when apps come and go.
- **Widgets.** Put widgets of your other apps on the home screen: in Settings, or with a long press on an empty part.
- **Your way.** Write how the AI should talk and behave. It can't change what needs your yes.
- **Assistant.** It can be the phone's digital assistant. The gesture opens the home screen, listening.
- **Chats** are saved on the server in a project named "Launcher". Conversations of one day go into one chat; Settings, Chats on your server, has other lengths. What the launcher does without the AI is only saved there if you want that.
- **Themes:** light, dark, black, high contrast, your wallpaper, or as the phone.

### Server or phone

Thinking, listening and the voice each have their own choice in Settings, Models and voice: your server, your server and then the phone when it is away, or this phone. The phone needs a model for each, which you download on the same page. Nothing is downloaded until you ask for it there. You can ask for several: they come one after the other, and each can be stopped. They go on while you use other apps or the screen is off, and by themselves after a restart.

| For | Tried with the launcher | Download |
|---|---|---|
| Thinking | Qwen3 1.7B | 1.1 GB |
| Listening | Moonshine tiny (English), or Whisper base (many languages) | 108 MB, 208 MB |
| Voice | Supertonic 2 | 85 MB |

Other GGUF models, Moonshine and Whisper models and Supertonic voices work too: from a link, from the folder "Models" in your files on the server, or from a file on the phone. Small models are slower than a server and make more mistakes. Knowledge, and remembering new things, wait for the server.

### Not there yet

Changing or deleting appointments, changing contacts, answering calls, pressing Send in other apps, two-person translation.

## Security

- Only the module `connection` can open connections. It refuses any address but your server's, and follows no redirects. The build fails if other code uses the network.
- The one exception is a model file whose download you start yourself. It must be encrypted, may only be passed on to where Hugging Face or GitHub keep their files, and never carries your server's key.
- A downloaded file is checked against its SHA-256 fingerprint when there is one. The AI runs in an isolated process, without network, files or permissions. Speech runs in a process of its own, but not an isolated one, because its engine has to open files by name.
- Without encryption (`http`), it connects only to a server on your own network, and only after you agree.
- The server's key is encrypted with a key that stays in Android's key storage. Nothing goes into backups.
- Fixed rules, not the AI model, decide what needs your yes. If those rules fail, nothing is done.
- The wake word is heard by a small model on the phone. Until then, sound is neither kept nor sent, and it doesn't listen while the phone is locked.
- Login codes in texts and notifications are hidden before the model sees them.
- Everything the app needs is inside the APK. The build checks every library against `gradle/verification-metadata.xml`.

## Install

Needs Android 10 or later on a 64-bit ARM phone. Install the APK from Releases. Google Play Protect blocks apps from the web that can read texts or notifications, so there is an edition without both, which can still send texts. For texts, calls and notifications, Android may first want you to open the app's info page and choose **Allow restricted settings** from the menu.

## How it is built

`app` only starts the modules, passes work between them and handles their faults. A module that fails is made again up to three times, then switched off with a "Try again" button, and the home screen stays. Modules know only `contracts`, never each other.

| Module | Its one job |
|---|---|
| `connection` | The only way to the server |
| `backend` | What LocalAI's calls look like |
| `router` | Picks who answers: the server or the phone |
| `catalogue` | What can be asked for, and simple commands that need no AI |
| `security` | What needs a yes, and hiding login codes |
| `communication` | The question on screen and its answer |
| `drawing` | Every screen and theme |
| `bubble` | The window that floats over other apps |
| `sound` | Microphone and speaker |
| `engine` | The engines on the phone: AI, listening, voice, and hearing when you stop talking |
| `downloads` | The download manager: one download at a time, the others queue |
| `models` | Checks, unpacks and keeps downloaded models |
| `scanner`, `deeplink` | Lists apps and shortcuts; opens them |
| `widgets` | Widgets of other apps |
| `logbook` | Keeps the debug log on the phone, and shares it when the person asks |
| `presence` | Stays running for the wake word, a conversation over other apps and downloads, and knows whether the phone is in use |
| `contacts`, `calls`, `texts`, `notifications`, `calendar`, `phonesettings` | One part of the phone each |
| `chats`, `memory`, `settings`, `translator` | As named |

```
./gradlew checkRules test lintRelease   # what every pull request must pass
./gradlew assembleRelease               # the APK, in app/build/outputs/apk/release
./gradlew assembleRelease -PwithoutReadingTexts   # an edition that Play Protect lets you install
```

After changing a library's version, run the same tasks once with `--write-verification-metadata sha256` and review the difference.

### On GitHub

Every pull request and every change to `main` is tested and linted, and the APK is built. It is at the bottom of the run's page under Artifacts, for 14 days, to anyone signed in to GitHub. Changes to `main` also build the edition that reads texts. A tag such as `v0.1.0` publishes both as a release: `LocalAI-Launcher-0.1.0.apk`, which Play Protect lets you install, and `LocalAI-Launcher-0.1.0-reads-texts.apk`.

Releases need a signing key, in the repository secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Without them, test builds still work, but each has a key of its own and can't update the one before. Make a key once, and keep a copy: without it, no later version can update the app.

```
keytool -genkeypair -keystore launcher.jks -alias launcher -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 launcher.jks   # the value of KEYSTORE_BASE64
```

## Licence

GPL-3.0. Packed in: [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache-2.0) with ONNX Runtime (MIT), [llama.cpp](https://github.com/ggml-org/llama.cpp) (MIT) with JSON for Modern C++ (MIT), Apache Commons Compress, IO, Lang and Codec (Apache-2.0), [Silero VAD](https://github.com/snakers4/silero-vad) (MIT), the wake word model [KWS Zipformer zh-en 3M](https://github.com/k2-fsa/sherpa-onnx/releases/tag/kws-models) (Apache-2.0), and the typefaces Bricolage Grotesque and Hanken Grotesk (OFL). Their licence texts are in `assets/licenses`.
