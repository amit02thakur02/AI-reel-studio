# AI Reel Studio by Akshat

A mobile-first, browser-based reel maker prototype. The project is separate from Global Market AI.

## Current prototype
- Multi-video selection (up to 10 clips)
- Local clip list and first-clip preview
- Browser-based sequential clip rendering to a downloadable WebM file (video track only; no audio mixing yet)
- Portrait 9:16, social 4:5 and landscape 16:9 preview framing
- UI controls for beautify, auto portrait, cinematic look, quality improvement, colour correction, smart cuts, beat-sync music and captions
- Music choice: AI-selected, user-supplied or none

## Roadmap
1. Scene/face-aware clip analysis and best-moment selection
2. Automatic trimming, sequencing and transitions
3. Face-aware portrait reframing and beautify options
4. Cinematic colour, stabilization and quality enhancement
5. Music selection and beat synchronization, captions and titles
6. Render, preview and export a 1080p MP4

## Run
Open `index.html` in a modern browser. The current version can render selected clips sequentially into a downloadable WebM file in browsers that support MediaRecorder and canvas capture. The first export is video-only: it does not mix source audio or uploaded music. Enhancement switches still record preferences only. AI scene analysis, automated best-moment selection, enhancement processing, transitions and MP4 export are not implemented yet.

## Principles
- Android-first and mobile-friendly
- Prefer free/local processing initially
- No paid APIs or subscriptions without explicit approval
- User clips remain local in the current prototype
