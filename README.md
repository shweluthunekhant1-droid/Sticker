# FREEPIX Sticker Studio

An Android-first sticker creator with a premium black-and-gold visual identity.

## Current implementation status

Implemented in the current feature branch:
- Android app shell with image picker and live 512 × 512 preview.
- Square crop, caption text, outline control, caption undo/redo, offline flat-background cutout, and touch-based manual eraser with adjustable brush size.
- PNG export to Pictures/FREEPIX, transparent static WEBP export, and share-sheet handoff for PNG/WEBP.
- WhatsApp static sticker ContentProvider for eligible local packs (3–30 transparent 512 × 512 WEBP files, each up to 100 KB), including a generated PNG tray icon and per-pack add action.
- Local sticker metadata persistence and validated ZIP pack import/export.
- Pack name and category metadata, search, favorites, rename, and delete controls.
- Unit-tested pack catalog search, category filtering, favorites, rename, and delete rules.

These are still incomplete and must not be presented as working features:
- Advanced subject-aware background removal and manual brush/lasso cutout (the current flat-color cutout is intentionally basic).
- GIF/video import, animated GIF preview, trim controls, and on-device transparent GIF export (binary transparency).
- True Telegram sticker-set creation/import and WhatsApp sticker-pack provider integration.
- Full editor undo/redo history and end-to-end device verification.

## Build and verification

GitHub Actions in `.github/workflows/android-ci.yml` builds a debug APK and runs JVM unit tests. A successful CI artifact is only a build output; it is not proof of installation or complete feature behavior on a physical Android device.

## Product constraints

- Local-first and no paid API dependency.
- Original artwork only.
- No public deployment as part of this build.
- Premium purchase UI remains unavailable until genuine billing is configured.
- Do not label the app release-ready until the full feature checklist, installation, and device verification pass.

## Remaining milestones

1. Complete robust editor tools, including transparent cutout and full undo/redo.
2. Implement GIF/video import, trimming, preview, and format-correct animated export.
3. Complete pack persistence, asset files, import/export, and validation; test WhatsApp provider on an installed WhatsApp device.
4. Integrate platform-correct Telegram and WhatsApp sticker-pack workflows.
5. Add automated tests, accessibility/privacy checks, and real-device verification.
