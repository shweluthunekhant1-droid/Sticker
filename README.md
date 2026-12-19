# FREEPIX Sticker Studio

An Android-first sticker creator with a premium black-and-gold visual identity.

## Current implementation status

This repository is being built from an empty starter repository. The first implementation milestone provides an Android application shell, image import, image preview, PNG export to the device's Pictures/FREEPIX folder, and a GitHub Actions Android build.

The advanced editor, transparent-background processing, animated GIF/video workflow, sticker-pack persistence, and Telegram/WhatsApp sticker-pack integrations are **not yet implemented or verified**. They must not be treated as available until their code and tests are complete.

## Build

The GitHub Actions workflow in `.github/workflows/android-ci.yml` builds a debug APK and uploads it as an artifact after a successful build and unit-test run.

## Product constraints

- Local-first and no paid API dependency.
- Original artwork only.
- No public deployment as part of this build.
- Premium purchase UI remains demo-only until genuine billing is configured.
- A generated APK is not considered release-ready until installation and feature verification are recorded.

## Planned milestones

1. Android shell, image import, preview, PNG export, CI build.
2. Editing tools: crop, resize, text, outline, decorations, undo/redo.
3. Transparent cutout workflow and static sticker validation.
4. Animated GIF/video editing and animated export validation.
5. Local sticker packs, metadata, import/export, categories and favorites.
6. Telegram and WhatsApp sharing integrations.
7. Device verification, accessibility, privacy and release checklist.
