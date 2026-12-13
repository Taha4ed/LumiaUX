<img src="logo.svg" alt="LumiaUX" width="88">

# LumiaUX

[Download beta 1](https://github.com/Taha4ed/LumiaUX/releases/tag/v0.1.0-beta.1) · [Türkçe](README.tr.md) · [Build](BUILD.md) · [GPL v3](COPYING)

LumiaUX creates custom icon themes for Xiaomi HyperOS 4. Preview a glass finish, adjust the light and logo size, then apply the theme or export an MTZ file. The interface is in Turkish.

**Experimental ARM64 beta.** Development testing used a Xiaomi 15 with the Rust/Flutter system launcher 8.01.02.7719. Other devices and ROMs are unverified. Direct application modifies the system icon archive using root. Save your current theme before testing.

## Try it

1. Download the signed APK from Releases. If you used the earlier HyperOS development port, restore its original theme first. LumiaUX has a separate package and cannot read that backup.
2. Open **Tüm ikonları temala**. Choose **Camı özelleştir** to preview the materials. Save with **Kaydet** and choose **Liquid Glass**. Monet and Flux-inspired styles are also available.
3. Approve root access only if you want direct application. Tap **System Launcher’ı yeniden başlat** after generation finishes. To export without writing the system archive, use **Seçenekler → Tüm uygulamaları MTZ’ye aktar**.
4. For wallpaper refraction, open **Seçenekler → Cam duvar kâğıdını ayarla**, choose a photo, position the lenses and preview the live wallpaper. Placement is manual.

**Before uninstalling or clearing data**, choose **Seçenekler → Özgün temayı geri yükle**, restart the launcher and verify your icons. The backup lives in the app’s private storage. If another theme replaced the active archive, restore it through Xiaomi Themes.

## Limits and optional modules

- Some icons can stretch briefly during the return-to-home animation. The beta does not change launcher transitions.
- The theme uses static PNGs. Wallpaper lenses do not follow icons across pages. Individual logo extraction and local MTZ import vary by app and ROM.
- LSPosed is optional. System UI scope listens for palette changes. System Launcher scope only detects native library loading. Neither is required for theme generation.
- Report issues with your device, ROM, launcher version and reproduction steps. Crop out personal information.

## Origin and license

Independent adaptation of [CherryPick Icons v0.3.3](https://github.com/immorgue/CherryPick-Icons/tree/v0.3.3) by immorgue and contributors. LumiaUX adds a HyperOS theme writer, system glyphs, glass controls and manual wallpaper lenses. Modified 2026-12-13. No affiliation with Xiaomi or the original project.

Distributed under [GNU GPL v3](COPYING), without warranty. See [credits and third-party licenses](THIRD_PARTY_NOTICES.md).
