name: Decisions
description: Architectural and design decisions
---

Decision 1 - Native Android (Kotlin) over Flutter or Rust

date: 2026-11-27 16:57
reason: Deep Android system hooks (WindowManager, NotificationListenerService, AccessibilityService) require native Kotlin/Java regardless. Skipping Flutter platform channels and Rust/JNI complexity keeps the codebase simple and buildable via GitHub Actions.

---

Decision 2 - Cloud-only AI inference & Cloud CI/CD

date: 2026-11-27 16:57
reason: Mobile-only development environment (no PC). Inference offloaded to NVIDIA NIM API; APK compilation offloaded to GitHub Actions.

---

Decision 3 - Bracketed [CMD:...] tags for system actions

date: 2026-11-27 16:57
reason: LLM outputs `[CMD:SCREENSHOT]`, `[CMD:BRIGHTNESS_UP]`, `[CMD:BRIGHTNESS_DOWN]`, `[CMD:OPEN_NAMA_APP]` at the end of responses; Kotlin parser strips tags from spoken dialogue and executes the corresponding Android action.

---
