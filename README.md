# Vezir Kıble

Sıfır harici kütüphane (`zero-dependency`) ile geliştirilmiş, **Android 2.2 (API 8) — Android 16 (API 36)** uyumlu, reklamsız ve gizlilik odaklı harita tabanlı kıble bulma uygulaması.

## Özellikler
- **Sıfır Kütüphane & Saf Java:** Harici SDK, AndroidX, Google Maps SDK veya Play Services içermez.
- **Pusulasız & Harita Tabanlı Kıble Doğrulama:** Telefon pusulası güvenilmez olduğunda varsayılan olarak kapalı başlar; Sokak Hizası, uydu görüntüsü ve Güneş yönü ile Kabe açısını doğrulamanızı sağlar.
- **8 Ücretsiz Harita Katmanı:** OpenStreetMap Standart, OSM Gece Modu, Esri Uydu, Esri Sokak, Esri Topoğrafik, OpenTopoMap, Esri Açık Gri, Esri Koyu Gri.
- **Gizlilik Odaklı:** Reklam yok, analitik takip yok, arka plan konumu (`ACCESS_BACKGROUND_LOCATION`) yok, bulut yedekleme kapalı (`allowBackup="false"`).
- **9 Dil Desteği:** Türkçe (varsayılan), İngilizce, Arapça (RTL), Almanca, Fransızca, Farsça, Urduca, Endonezce, Rusça.

## Gizlilik Politikası
- Canlı sayfa: https://devezir.github.io/vezir-kible/privacy-policy.html

## Derleme ve Test
```powershell
# Domain birim testleri (saf Java)
javac -source 8 -target 8 -encoding UTF-8 -d build\test-classes app\src\main\java\com\vezir\kible\domain\*.java app\src\main\java\com\vezir\kible\domain\model\*.java app\src\main\java\com\vezir\kible\domain\compass\*.java app\src\test\java\com\vezir\kible\domain\DomainTestRunner.java
java -cp build\test-classes com.vezir.kible.domain.DomainTestRunner

# İmzalı APK + Google Play AAB derleme (geliştirme anahtarıyla)
.\build-apk.ps1

# Google Play Store Upload Keystore ile release derleme (APK + AAB)
.\build-apk.ps1 -Format both -Release
```

Google Play Store yükleme adımları için [PLAY_STORE_GUIDE.md](PLAY_STORE_GUIDE.md) dosyasına bakın.

## Harita Verisi & Lisans
Harita karoları © [OpenStreetMap](https://www.openstreetmap.org/copyright) katkıcıları (ODbL), Esri ve OpenTopoMap tarafından sağlanmaktadır. Uygulama kodu [MIT Lisansı](LICENSE) altındadır.
