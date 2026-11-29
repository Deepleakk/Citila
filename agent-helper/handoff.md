name: Handoff
description: Current state for the next session
---

updated: 2026-11-29 08:46
in progress: Fix bugs di SetupActivity + MainActivity + tambah fitur baru
blocked by: none
next step: Fix semua bugs berikut sekaligus lalu push ke main:
  1. Language switch — ganti teks app ke Bahasa Indonesia / English
  2. Theme — smooth transition warna (ValueAnimator background), border tetap sesuai pilihan
  3. Permissions page — tambahin Overlay, Accessibility, File (/sdcard/maith), fix Allow→Allowed
  4. Model dropdown — fix width nyangkut (set minWidth / match_parent di modelMenu)
  5. Chat session — fix stopWorking parent chain yang salah bikin crash/hilang
  6. Tombol + attachment — bottom sheet: File, Camera, Photo
  7. Welcome! — font Dancing Script via Typeface dari assets, path/stroke animation via Canvas
  8. CMD:TERMINAL — jalanin shell command di proot via ProcessBuilder, hasilnya balik ke AI
  9. File workspace — permission card + buat folder /sdcard/maith otomatis
open questions:
  - Path proot di HP user: kemungkinan /data/data/com.termux/files/usr/bin/bash atau /bin/sh
  - Font Dancing Script perlu di-download ke assets/fonts/ manual
