# AI Reel Studio by Akshat

A mobile-first, browser-based reel maker prototype. This project is separate from Global Market AI.

## Current implementation

- Multi-video selection, adding more clips, removing clips, and local clip preview.
- On-device video conversion using FFmpeg 0.12.6 (H.264 video and AAC audio) before montage rendering.
- Reel duration presets (15, 30, 60 seconds) and smart-highlight scan option.
- Portrait 9:16, social 4:5 and landscape 16:9 framing controls.
- Story mood, visual look, motion, effect-strength and timing controls.
- Optional user-selected music, music preview, trim controls and Android device audio-library bridge.
- Browser-side montage rendering and export flow, with WebM metadata repair support.
- Android WebView wrapper and GitHub Actions debug-APK build.

## Important limitations

- A successful GitHub APK build proves compilation only; it does not prove that video conversion or reel export works on a physical Android phone.
- The Android wrapper currently loads the hosted web app at `https://ai-reel-studio-by-akshat.onrender.com`; it does not package the web editor as a local Android asset.
- FFmpeg and WebM repair libraries are downloaded from public CDNs at runtime. First-time conversion requires a working network connection and sufficient device memory/storage.
- Smart highlight selection is a local heuristic, not semantic AI scene understanding.
- Story themes do not identify people or infer relationships.
- True face-aware portrait reframing, AI beautification, stabilization, and guaranteed 1080p MP4 output are not claimed as complete.
- Browser codec support, memory limits and backgrounding can still cause export failures; test on the target phone before treating an export as production-ready.

## Build

Open `index.html` in a modern browser for the web editor. Android debug APK builds run through GitHub Actions using Gradle 8.9 and Java 17.

## Principles

- Android-first and mobile-friendly.
- Prefer free/local processing initially.
- No paid APIs, subscriptions or services without explicit approval.
- User clips are processed locally in the browser; no video upload backend is configured by this prototype.
