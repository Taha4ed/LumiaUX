<img src="logo.svg" alt="LumiaUX" width="88">

# LumiaUX

LumiaUX İngilizce açılır. Türkçeye geçmek için **Options → Language → Türkçe** yolunu kullan.

[Beta 6 APK indir · ARM64](https://github.com/Taha4ed/LumiaUX/raw/1feaa9d663a620b95614501065d1e095b6b6a945/LumiaUX-v0.1.0-beta.6-arm64.apk) · [Tüm sürümler](https://github.com/Taha4ed/LumiaUX/releases) · [English](README.md) · [Derleme](BUILD.md)

LumiaUX, Xiaomi HyperOS 4 için ikon temaları üretir. Camın derinliğini, renk tonunu, ışık yönünü ve logo boyutunu önizleyebilir, ardından temayı uygulayabilir veya MTZ olarak dışa aktarabilirsin.

**Deneysel ARM64 sürümü.** Geliştirme sırasında Xiaomi 15 ve Rust/Flutter tabanlı 8.01.02.7719 sistem başlatıcısı kullanıldı. Diğer ROM ve cihazlar doğrulanmadı. Doğrudan uygulama, root ile sistemin ikon arşivini değiştirir. Başlamadan önce temanın yedeğini sakla.

## Kurulum ve geri dönüş

1. Önceki HyperOS deneme sürümünü kullanıyorsan önce o uygulamadan özgün temayı geri yükle. LumiaUX ayrı kurulur ve eski uygulamanın yedeğine erişemez.
2. APK’yı kur. **Tema seç → Camı özelleştir** menüsünde bir görünüm seç. **Kaydet → Liquid Glass** ile uygula. Monet ve Flux esintili stiller de var.
3. İşlem bitince **Başlatıcıyı yenile** düğmesine dokun. Sisteme yazmadan dosya üretmek için **Seçenekler → Tüm uygulamaları MTZ’ye aktar** yolunu kullan.
4. Canlı kırılma için **Seçenekler → Cam duvar kâğıdını ayarla** bölümünde fotoğrafını seç, mercekleri ikonların altına yerleştir ve önizle.
5. **Uygulamayı silmeden veya verilerini temizlemeden önce** Seçenekler → Özgün temayı geri yükle adımını tamamla. Başlatıcıyı yeniden başlatıp sonucu kontrol et. Yedek uygulamanın özel alanında tutulur. Etkin arşivi başka bir tema değiştirdiyse Xiaomi Temalar üzerinden geri dön.

## Bilinen sorunlar

- Ana ekrana dönerken bazı ikonlar kısa süreliğine dikey uzayabilir.
- PNG ikonlar sabittir. Canlı duvar kâğıdındaki mercekler sayfalar arasında ikonları otomatik izlemez.
- Logo çıkarımı ve MTZ içe aktarma sonuçları uygulamaya ve ROM’a göre değişebilir.
- LSPosed isteğe bağlıdır. System UI kapsamı palet değişimini izler. System Launcher kapsamı yalnızca native kitaplığın yüklenmesini algılar.

## Kaynak ve lisans

LumiaUX, immorgue ve katkıda bulunanların [CherryPick Icons 0.3.3](https://github.com/immorgue/CherryPick-Icons/tree/v0.3.3) projesinden uyarlanmıştır. 13 Aralık 2026 tarihinde HyperOS tema yazıcısı, sistem logoları, cam ayarları ve duvar kâğıdı mercekleriyle değiştirildi. Bağımsız bir projedir. Xiaomi veya CherryPick ekibiyle resmî bağlantısı yoktur.

[GNU GPL v3](COPYING) kapsamında garantisiz dağıtılır. [Katkılar ve üçüncü taraf lisansları](THIRD_PARTY_NOTICES.md).
