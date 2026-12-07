# Project ACE — Autonomous Content Engine

**Project ACE** is a native Android application built with Kotlin and Jetpack Compose that operates an autonomous, multi-agent content creation, on-device video rendering, publishing, and performance-learning studio.

---

## Live Preview & Build Links

- **Shared App Preview:** [Launch Project ACE Preview](https://ais-pre-guhmsz6eof6lqesilpdiq3-44949539893.asia-east1.run.app)
- **Development Streaming Preview:** [Open Development Build](https://ais-dev-guhmsz6eof6lqesilpdiq3-44949539893.asia-east1.run.app)
- **Local Build Artifact:** `app-debug.apk` (generated in `.build-outputs/app-debug.apk`; release APKs and AABs can also be exported via the **AI Studio Settings menu**).

---

## Architecture Overview

Project ACE uses a **Hybrid Cloud + On-Device Pipeline** designed around Android background execution, battery, and security constraints:

| Layer | Technology | Responsibility |
| --- | --- | --- |
| **UI & Navigation** | Jetpack Compose, Material 3, Navigation Compose (`@Serializable` routes) | Dark Mission-Control UI (`NavigationRail` on wide screens, bottom `NavigationBar` + 14-section Command Hub on handhelds) |
| **State & Architecture** | MVVM (`AceViewModel`), Kotlin Coroutines & `StateFlow` | Reactive Firestore + Room synchronization with two-tier error unwrapping |
| **Auth & Cloud Backend** | Firebase Auth (Google Sign-In via Credential Manager), Cloud Firestore, Firebase App Check | Multi-tenant user isolation (`users/{userId}/...`), strict schema validation rules, immutable audit trail |
| **AI & Inference** | Firebase AI Logic (`Firebase.ai` Gemini models & Imagen/Nano Banana) + BYOK REST adapters | Structured JSON orchestration, scriptwriting, fact-checking, scene generation, and OpenAI / Anthropic / Gemini BYOK routing |
| **On-Device Media** | Jetpack **Media3 Transformer**, Media3 Effect, ExoPlayer, Android TTS / ElevenLabs / OpenAI TTS | Local `1080x1920`, `1920x1080`, and `1080x1080` H.264/AAC MP4 assembly, overlays, QA verification, and inline playback |
| **Local Persistence & Vault** | Room Database (`AceDatabase`), DataStore Preferences, Android Keystore (`AES/GCM/NoPadding`) | Workflow recovery checkpoints, idempotency task locks, research quota cache, encrypted customer credentials |
| **Autonomous Scheduling** | WorkManager (`AutonomousCycleWorker`), `AlarmManager`, `AceBootReceiver` | Reboot recovery, online connectivity gating, foreground `dataSync` service execution |

---

## 13-Agent Autonomous Pipeline

| Agent | Role | Core Responsibility |
| --- | --- | --- |
| `01` | **Central Orchestrator** | Coordinates 10-phase workflows, Room checkpoints, budget gates, kill switch, and crash recovery |
| `02` | **YouTube Research Agent** | Queries YouTube Data API v3 (with 6h Room cache) or labeled AI estimates to surface niche velocity |
| `03` | **Content Intelligence Agent** | Synthesizes original topic opportunities and content gaps with explicit uncertainty notes |
| `04` | **Scriptwriting Agent** | Generates complete 14-component retention-optimized scripts for Shorts and long-form video |
| `05` | **Fact-Checking Agent** | Audits factual claims, dates, and citations before production proceeds |
| `06` | **Creative Director Agent** | Produces scene breakdowns, camera movement directives, captions, and sound design notes |
| `07` | **Voice Generation Agent** | Synthesizes narration via ElevenLabs (BYOK), OpenAI TTS (BYOK), or on-device Android TTS |
| `08` | **Visual Asset Agent** | Generates scene imagery via Gemini visual models with editorial graphic plate fallback & provenance |
| `09` | **Video Editing Agent** | Assembles and transcodes multi-format MP4 exports locally using Jetpack Media3 Transformer |
| `10` | **Thumbnail & Metadata Agent** | Crafts non-clickbait titles, descriptions, tags, hashtags, and 1280x720 thumbnails |
| `11` | **Publishing Agent** | Dispatches uploads with SHA-256 idempotency keys or prepares Android `FileProvider` Share Sheet packages |
| `12` | **Performance Analytics Agent** | Collects measured views, watch time, retention duration, and engagement via YouTube Analytics |
| `13` | **Self-Improvement Agent** | Generates isolated per-channel optimization hypotheses without modifying security or budget caps |

---

## 14-Section Mission-Control Studio

1. **Home Dashboard & Central Control Panel** — Start, Pause, Resume, Stop, Run Cycle Now, Live Pipeline Checkpoints, Spend KPIs, and Emergency Kill Switch.
2. **AI Agents (13)** — Real-time agent role directory, active phase pointer, and local task history.
3. **Research Centre** — Live YouTube niche scanner with `MEASURED API` vs `AI ESTIMATED` badges and one-tap script drafting.
4. **Content Calendar** — Scheduled cadence (`DAILY` / `WEEKLY` / `MANUAL`), daily quotas, and checkpoint queue.
5. **Script Studio** — Topic briefing, full 14-component script inspector, fact-check summary, and human Approve / Reject controls.
6. **Video Production** — Android Photo Picker (`PickVisualMedia`) attachment, Media3 MP4 rendering trigger, QA status, and inline ExoPlayer preview.
7. **Published Content** — Multi-platform dispatch, idempotency verification, external links, and Share Sheet export.
8. **Analytics** — Live YouTube Analytics sync and Compose `Canvas` telemetry charts.
9. **Learning Intelligence** — Channel-scoped A/B experiment hypotheses and confidence tracking.
10. **Integrations & Vault** — Encrypted BYOK & OAuth credential configuration, masked suffix display, live connection tests, and key revocation.
11. **API & Cost Usage** — Daily/monthly USD meters, per-provider spend limits, and Media3 `$0` local render accounting.
12. **Automation Settings** — Schedule cadence, quotas, approval gates, preferred engines, and Android Exact Alarm diagnostics.
13. **Notifications** — System alerts, offline pauses, budget gates, and pending approval deep-links.
14. **Security & Privacy** — Tenant isolation overview, Android Keystore vault wipe, immutable audit logs, and Google Sign-Out.

---

## Customer-Owned Credentials (BYOK)

ACE never hardcodes external provider keys. Each authenticated user supplies and tests their own credentials inside **Section 10 (Integrations & Vault)**, stored per-user inside `KeystoreVault` using hardware-backed `AES-256-GCM`:

- **AI Inference:** Firebase AI Logic (zero-key App Check verified), Google Gemini API (BYOK), OpenAI API (BYOK), Anthropic Claude (BYOK)
- **Voice Synthesis:** On-Device Android Speech Engine (`$0`), ElevenLabs (BYOK), OpenAI TTS (BYOK)
- **Research & Publishing:** YouTube Data API v3 + YouTube OAuth 2.0 (resumable MP4 upload & analytics), Meta Instagram Reels Graph API & TikTok Content Posting API (via customer HTTPS Staging Endpoint or Android Share Sheet fallback)

---

## Build, Verification & Security

### Prerequisites
- Android Gradle Plugin `9.1.1`, Kotlin `2.4.21`, `compileSdk 36`, `minSdk 24`, `targetSdk 36`, Java `11`
- Google Sign-In (`CredentialManager`) and Firebase configuration (`app/google-services.json`, `firebase_applet_config.xml`)

### Local Commands

```bash
# Compile debug APK
gradle :app:assembleDebug

# Run core JVM unit tests (cost governance, scheduler, schema safety)
gradle :app:testDebugUnitTest --tests com.example.AceCoreUnitTest

# Run Firestore security rules tests against local emulator
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

### Security Notes
- Never commit `.env`, `debug.keystore`, or personal API keys (`.gitignore` excludes `.env`, `local.properties`, and `debug.keystore`).
- Android permissions in `AndroidManifest.xml` are strictly least-privilege (`INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `SCHEDULE_EXACT_ALARM`) and use the zero-permission Android Photo Picker for media selection.
