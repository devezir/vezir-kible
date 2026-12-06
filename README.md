# Vezir Kıble

Sıfır harici kütüphane (`zero-dependency`) ile geliştirilmiş, **Android 2.2 (API 8) — Android 15+ (API 35)** uyumlu hafif kıble bulma uygulaması.

## Özellikler
- **Sıfır Kütüphane & Saf Java:** Harici SDK, AndroidX veya Play Services içermez (~45 KB APK).
- **Gizlilik Dostu Konum (`ACCESS_COARSE_LOCATION`):** Kesin GPS konumu istemez; yalnızca yaklaşık konum kullanır ve kullanıcı konumu buluta yedeklenmez (`allowBackup="false"`).
- **Sokak Haritası Altlığı (OpenStreetMap):** Web Mercator tile motoru, yoğunluk ölçekleme, üst-zoom fallback, çift katmanlı cache (dinamik bellek LRU + 24 MB disk cache).
- **Sensörden Bağımsız Doğrulama:**
  - **Manuel Pin:** Haritayı sürükleyerek pini tam sokağınıza yerleştirebilirsiniz.
  - **Sokak Hizası Modu:** Haritayı önünüzdeki gerçek sokağa göre döndürerek pusula sensörü bozuk olsa bile kıble yönünü bulabilirsiniz.
  - **Güneş Yönü Göstergesi:** Gündüz saatlerinde Güneş azimutunu harita üzerinde gösterir.
- **Akıllı Pusula & Uyarılar:** Eğim telafisi (yatay ve dik tutuş), manyetik sapma düzeltmesi (`GeomagneticField`), kalibrasyon/manyetik parazit uyarısı ve hizalanmada tek seferlik titreşim.
- **Çoklu Dil:** Türkçe (varsayılan), İngilizce, Arapça (RTL), Almanca, Fransızca, Farsça, Urduca, Endonezce, Rusça.

## Derleme ve Test
```powershell
# Domain birim testleri (saf Java)
javac -source 8 -target 8 -encoding UTF-8 -d build\test-classes app\src\main\java\com\vezir\kible\domain\*.java app\src\main\java\com\vezir\kible\domain\model\*.java app\src\test\java\com\vezir\kible\domain\DomainTestRunner.java
java -cp build\test-classes com.vezir.kible.domain.DomainTestRunner

# İmzalı APK derleme
.\build-apk.ps1
```

## Harita Verisi & Lisans
Harita karoları © [OpenStreetMap](https://www.openstreetmap.org/copyright) katkıcıları (ODbL) tarafından sağlanmaktadır. Uygulama kodu MIT Lisansı altındadır.
