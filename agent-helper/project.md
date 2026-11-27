name: Project
description: Stable project facts, paths, and endpoints
---

Item 1 - API Endpoint

endpoint: https://integrate.api.nvidia.com/v1/chat/completions (OpenAI-compatible)
provider: NVIDIA NIM API (key configured by user at runtime, never stored in repo)

---

Item 2 - Target Android Components

- UI & Floating Overlay: WindowManager (`SYSTEM_ALERT_WINDOW`), Glide or Lottie for 2D sprites/GIFs
- Voice Pipeline: `SpeechRecognizer` + `TextToSpeech` (`RECORD_AUDIO`)
- Notification Reader: `NotificationListenerService` (`BIND_NOTIFICATION_LISTENER_SERVICE`)
- System Action Executor: `AccessibilityService` (`BIND_ACCESSIBILITY_SERVICE`)
- Networking: OkHttp / Retrofit (`INTERNET`)
- CI/CD: `.github/workflows/build.yml` (JDK 17, `./gradlew assembleDebug`, upload `app-debug.apk`)

---
