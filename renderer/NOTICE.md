# CherryPick Icons renderer for HyperOS

[CherryPick Icons v0.3.3](https://github.com/immorgue/CherryPick-Icons/releases/tag/v0.3.3) by immorgue and contributors supplies the wallpaper and system palette selection, bitmap glyph tone, and flat glyph extraction. The copied code is under GNU GPL version 3. See `COPYING` and the source in `src/com/cosmod/launcherglass/util`.

`AutoIconStyle.kt` omits a launcher-only material selector. `GlyphExtraction.kt` moves the original flat bitmap glyph extraction from `ui/AppearanceIcons.kt` into a standalone object. `CherryRenderer.kt` combines those sources with Android adaptive icons and renders 256 × 256 PNG-ready bitmaps using a software Canvas for HyperOS Themes. Its Flux appearance uses a static gradient and rim. It requires no LSPosed hooks or runtime blur.
