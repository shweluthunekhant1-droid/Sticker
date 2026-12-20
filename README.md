# FREEPIX Sticker Studio

Android-first, local-first sticker creator with a premium black-and-gold interface.

## V2 upgrade work in progress

- V2 app version metadata (`2.0.0`, version code 2).
- Caption styling controls for text size, vertical placement, and color; these settings participate in editor undo/redo.
- Motion Path Studio with touch-drawn paths, animated on-canvas preview, duration and scale controls, optional rotation along the path, looping GIF export, and animated WEBP export for WhatsApp-sized packs.

## Implemented in the current feature branch

- Android app shell with image picker and a 512 × 512 sticker preview.
- Square crop, caption text, outline controls, emoji decorations, basic flat-color background removal, and touch-based manual eraser.
- PNG and static WEBP export to `Pictures/FREEPIX`.
- GIF and video import through separate pickers, animation preview, trim controls, and animated GIF export.
- Animated WEBP export intended for WhatsApp animated stickers, with a 512 × 512 canvas, a 10-second duration ceiling, and a 500 KB output ceiling.
- Local pack metadata persistence, pack search, category filtering, favorites, rename, delete, and ZIP pack import/export with basic path and size validation.
- WhatsApp Android ContentProvider workflow for separate static and animated WEBP packs. Each pack must contain 3–30 eligible stickers; static files are limited to 100 KB and animated files to 500 KB. Pack registration still requires runtime verification with WhatsApp installed.
- Unit tests for pack catalog rules, export validation, GIF structure, and JVM decoding of larger GIF frames after LZW dictionary growth.

## Known limitations — not release-ready

- Background removal is a basic flat-color method, not AI/subject-aware segmentation. Manual eraser is basic.
- Editor undo/redo now records up to 50 snapshots across source image, caption, crop, cutout, eraser marks, brush size, outline, and border settings. Animation trim controls and pack/library operations are separate from editor history.
- Telegram pack creation is not integrated. Static WEBP/PNG files can be shared manually with Telegram's sticker-management workflow. Telegram animated WEBM/TGS export is not implemented; GIF and animated WEBP are not Telegram animated-sticker formats.
- WhatsApp ContentProvider registration and animated WEBP decoding/encoding have not yet been verified on a physical Android device.
- No physical-device installation, performance, accessibility, or end-to-end sharing test has been completed.

## Build and verification

GitHub Actions builds the debug APK and runs JVM unit tests. CI success verifies compilation and automated tests only; it does not prove correct behavior on a physical phone or inside Telegram/WhatsApp.

The V2 branch is under active development. Motion GIF/WEBP export and caption-style changes still require CI verification and physical-device checks. Do not treat this branch as a release build until the agreed V2 checklist and CI pass.

## Product constraints

- Local-first; no paid API dependency.
- Original artwork only.
- No public deployment as part of this development task.
- Premium purchases remain unavailable until genuine billing is configured.
- No APK is being presented as final until the agreed V1 scope is completed and verified.
