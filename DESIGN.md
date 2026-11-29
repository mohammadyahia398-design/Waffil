---
version: 1
name: "Waffil"
description: "A calm, personal manga and manhwa library for Android."
colors:
  primary: "#1E594A"
  background: "#F4F6F2"
  surface: "#FFFFFF"
  text: "#172A27"
  muted: "#71807B"
  accent: "#B9D6C9"
typography:
  sans:
    fontFamily: "Android system sans-serif"
  mono:
    fontFamily: "Android system monospace"
rounded:
  card: "1.5rem"
  control: "0.875rem"
spacing:
  page-inset: "1.25rem"
  section-gap: "1rem"
components:
  button: {}
  card: {}
---

# Waffil Design System

## Creative North Star
A quiet reading room translated into a pocket-sized Android library: deep botanical green, warm paper-like surfaces, and restrained editorial typography. The signature is a single deep-green collection panel, not decorative chrome.

## Product context and register
- **Audience and primary job:** A personal manga/manhwa reader; collect and open local comic files.
- **Target market(s):** Personal Android use; no market-specific localization contract has been established.
- **Locale policy:** Follow Android system locale; user-facing copy is currently English.
- **Usage scene:** One-handed phone use, short browsing sessions, long reading sessions.
- **Register:** Warm, concise, practical.
- **Memorable signature:** Deep-green library hero against a soft neutral canvas.
- **Restraint:** No imitation of Mihon's screens; no ornamental gradients outside the hero surface.
- **Anti-references:** Dense catalog dashboards and generic neon AI interfaces.
- **Token ownership/runtime mapping:** This file documents the Compose color values in `ui/theme/Theme.kt`; update both together.

## Colors
Use botanical green for primary actions, dark ink for high-priority text, muted green-gray for supporting copy, and white cards on a soft neutral background. Maintain readable contrast and do not use color as the only status cue.

**Dark and AMOLED themes** (Settings → Appearance → Theme): ink `#E3ECE8`, muted `#94A39E`, canvas `#121816` (AMOLED `#000000`), surface `#1B2320` (AMOLED `#0D0F0E`), accent `#7FC4AB`, mint `#243530` (AMOLED `#16201D`). Filled brand surfaces with white text (hero, unread badge) keep `#1E594A` in every theme.

## Typography
Use Android's system sans-serif for broad device compatibility. Large display text is reserved for the library hero; file names remain compact and readable.

## Layout
Use a single-column, scrollable library with 20dp horizontal insets, generous card spacing, and no fixed-height content areas. Respect system insets and the virtual keyboard.

## Elevation and shapes
Prefer tonal separation over shadows. Cards use generous rounded corners; icon containers use smaller rounded shapes. Avoid decorative borders and excessive elevation.

## Components
- Primary actions use filled green or white-on-green treatment.
- File rows expose explicit open-with and remove actions.
- Empty state explains how to add local files.
- Loading and error feedback must preserve entered/library state.

## Motion
Keep transitions short and purposeful. Respect Android animation scale settings.

## Do's and Don'ts
- Do keep the library visually quiet and easy to scan.
- Do label external opening clearly.
- Don't imply that the built-in reader or online source catalog is already implemented.
- Don't request broad storage access; use Android's Storage Access Framework picker.
