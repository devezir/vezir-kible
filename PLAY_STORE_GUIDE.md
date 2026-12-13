# Vezir Kıble v1.0.0 — Google Play Store Yayın ve Uyumluluk Rehberi

Bu rehber, **`mjmirza/app-store-compliance`** Play Store red önleme standartları ve **bireysel Google Play Developer hesabı (3A)** gereksinimlerine göre hazırlanmıştır.

---

## 1. Ön Gönderim Uyumluluk Denetimi (`app-store-compliance` Kontrol Listesi)

| Kontrol Kalemi | Durum | Açıklama |
|---|---|---|
| Uygulama Paketi (`.aab`) | Hazır | `.\build-apk.ps1 -Format both -Release` ile `build\vezir-kible-v1.0.0.aab` üretilir ve `bundletool validate` ile doğrulanır. |
| `targetSdkVersion` | `36` (Android 16) | Play Store 2026 yeni uygulama şartını karşılar (`AndroidManifest.xml`). |
| `minSdkVersion` | `8` (Android 2.2) | Sıfır dış kütüphane sayesinde uyumluluk korunur. |
| `android:exported` | Tamam | `MainActivity` (`true`), `SettingsActivity` (`false`), `DiagnosticsActivity` (`false`) açıkça tanımlı. |
| `android:allowBackup` | `false` | Kullanıcı konum geçmişi ve tercihleri buluta yedeklenmez. |
| Arka Plan Konumu | Yok | `ACCESS_BACKGROUND_LOCATION` istenmez; sadece ön planda konum kullanılır. |
| GPS Donanım Kısıtı | Yok | `android.hardware.location.gps` (`required="false"`) tanımlı; Wi-Fi tabletler elenmez. |
| Şifreli Ağ Trafiği | HTTPS | Tüm harita karosu istekleri HTTPS kullanır; cleartext HTTP yoktur. |
| Reklam / Analitik / Tracker | Yok | Sıfır üçüncü taraf SDK; `AD_ID` izni kullanılmaz. |
| Gizlilik Politikası URL'si | Canlı | `https://devezir.github.io/vezir-kible/privacy-policy.html` |
| Uygulama İçi Gizlilik Linki | Var | `Ayarlar → Hakkında → Gizlilik Politikası` üzerinden açılır. |
| Harita Atfı & User-Agent | Var | Ekranda aktif katman atfı ve `VezirKible/1.0.0` `User-Agent` başlığı bulunur. |

---

## 2. Google Play Data Safety (Veri Güvenliği) Formu Cevapları

Play Console → **Uygulama içeriği → Veri güvenliği** bölümünde şu şekilde ilerleyin:

1. **Uygulamanız gerekli kullanıcı verisi türlerinden herhangi birini topluyor veya paylaşıyor mu?**
   - **Evet** (Google Play politikasına göre cihaz dışına çıkmasa veya yalnızca konum bazlı hesaplama için kullanılsa dahi konum izni isteyen uygulamalarda konum erişiminin beyan edilmesi gerekir; alternatif olarak yalnızca cihaz içi geçici işlem durumunu açıkça belirtin).
   - **Önemli not:** Uygulama geliştirici sunucusuna hiçbir veri göndermediği için **Veri toplama** ve **Veri paylaşımı** sorularında aşağıdaki güvenli seçimi yapın:
     - **Konum → Yaklaşık konum (Approximate location):**
       - Toplanıyor mu? **Evet (yalnızca geçici olarak işlenir / Processed ephemerally)**
       - Paylaşılıyor mu? **Hayır**
       - Kullanıcıların bu verinin toplanmasını seçme/reddetme hakkı var mı? **Evet** (Konum izni olmadan manuel harita kaydırma ile çalışır).
       - Kullanım amacı: **Uygulama işlevselliği (App functionality)** — Kıble açısını hesaplama ve haritayı konumunuza ortalama.
     - **Konum → Tam konum (Precise location):**
       - Toplanıyor mu? **Evet (yalnızca geçici olarak işlenir / Processed ephemerally)**
       - Paylaşılıyor mu? **Hayır**
       - Kullanıcı isteğe bağlı mı? **Evet**
       - Kullanım amacı: **Uygulama işlevselliği (App functionality)**
2. **Aktarım sırasında veriler şifreleniyor mu?**
   - **Evet** (Harita karosu indirmeleri HTTPS üzerinden yapılır; konum cihaz dışına aktarılmaz).
3. **Kullanıcıların veri silme talebinde bulunabileceği bir yol var mı?**
   - Konum ve tercihler yalnızca cihazda tutulduğu ve uzak sunucuda hesap/veri saklanmadığı için uygulama içi tercihler uygulama kaldırıldığında veya uygulama verileri temizlendiğinde tamamen silinir.
4. **Reklam Kimliği (Advertising ID):**
   - Uygulama Reklam Kimliği kullanmıyor → **Hayır** seçin.

---

## 3. Mağaza Girişi Metinleri (Store Listing)

### Türkçe (`tr-TR` — Ana Dil)
- **Uygulama adı:** `Vezir Kıble`
- **Kısa açıklama (maks. 80 karakter):**
  `Pusula bozuksa bile sokak haritası, uydu ve Güneş ile doğru kıble yönünü bulun.` *(80 karakter)*
- **Tam açıklama:**
```text
Vezir Kıble, telefon pusulalarının sık sık şaştığı veya manyetik parazitten etkilendiği durumlarda dahi kıble yönünü güvenle bulabilmeniz için tasarlanmış, reklamsız ve gizlilik odaklı bir harita tabanlı kıble bulucudur.

Öne Çıkan Özellikler:
• Harita & Sokak Hizası Modu: Cihaz pusulasına güvenmek zorunda kalmadan sokak haritası veya uydu görüntüsü üzerinden çevrenizdeki binalara ve yollara göre Kabe yönünü görün.
• Güvenli Başlangıç & Pusula Testi: Pusula varsayılan olarak kapalı başlar; dilerseniz 10 saniyelik 90° pusula testiyle sensörünüzün doğruluğunu kontrol edip açabilirsiniz.
• 8 Farklı Harita Katmanı: Standart Sokak (OSM), Gece Modu, Esri Uydu, Esri Sokak, Esri Topo, OpenTopoMap, Açık Gri ve Koyu Gri.
• Güneş Yönü Göstergesi: Gündüz saatlerinde Güneş'in konumunu harita üzerinde göstererek ek doğrulama sağlar.
• İmleç Kilitleme & Konum Esnekliği: İmleci konumunuza kilitleyebilir veya konum izni vermeden haritayı sürükleyerek yerinizi kendiniz seçebilirsiniz.
• Reklamsız ve Takipsiz: Sıfır harici kütüphane, sıfır reklam, sıfır analitik izleme. Konumunuz yalnızca cihazınızda kıble açısı hesaplamak için kullanılır.
• 9 Dil Desteği: Türkçe, İngilizce, Arapça, Almanca, Fransızca, Farsça, Urduca, Endonezce ve Rusça.
```

### İngilizce (`en-US`)
- **App name:** `Vezir Qibla` (veya `Vezir Kıble`)
- **Short description (max 80 chars):**
  `Find Qibla accurately using street maps, satellite imagery, and Sun direction.` *(78 chars)*
- **Full description:**
```text
Vezir Kıble is an ad-free, privacy-first, map-based Qibla finder built for situations where phone compasses drift or suffer from magnetic interference.

Key Features:
• Street & Map Alignment Mode: Find the direction of the Kaaba by aligning the map with real streets, buildings, or satellite landmarks—even with the compass turned off.
• Guided Compass Check: Starts with the compass off by default; test your sensor in 10 seconds with a simple 90° turn before enabling it.
• 8 Map Layers: OpenStreetMap Standard & Dark, Esri Satellite, Esri Street, Esri Topo, OpenTopoMap, Light Gray, and Dark Gray.
• Sun Direction Indicator: Displays the solar azimuth on the map during daytime for extra verification.
• Pin Lock & Optional Location: Lock the pin to your location or pan the map manually without granting location permission.
• No Ads, No Tracking: Zero third-party SDKs, zero analytics, and zero cloud backups. Your location is processed strictly on-device.
• 9 Languages: Turkish, English, Arabic, German, French, Persian, Urdu, Indonesian, and Russian.
```

- **Kategori:** `Tools` (Araçlar) veya `Lifestyle` (Yaşam Tarzı)
- **Etiketler:** Qibla, Compass, Map, Prayer Direction
- **Gizlilik Politikası URL'si:** `https://devezir.github.io/vezir-kible/privacy-policy.html`

### IARC İçerik Derecelendirmesi Cevapları
- Şiddet, cinsellik, küfür, korku, kumar, uyuşturucu/alkol: **Hayır**
- Kullanıcıların birbiriyle etkileşimi (sohbet/paylaşım): **Hayır**
- Kişisel veri paylaşımı / uygulama içi satın alma / reklam: **Hayır**
- Beklenen sonuç: **PEGI 3 / Everyone (Herkes için)**

---

## 4. Mağaza Görselleri (`store-assets/`)
- **Uygulama İkonu (512×512 PNG):** `store-assets/ic_launcher_512.png`
- **Öne Çıkan Grafik / Feature Graphic (1024×500 PNG):** `store-assets/feature_graphic_1024x500.png`
- **Telefon Ekran Görüntüleri (En az 2 adet):** Telefonundan veya emülatörden harita görünümü + açık araç menüsü ekran görüntüsü çekip yüklemelisin (önerilen: 1080×1920 veya 1080×2400 PNG/JPG).

---

## 5. Bireysel Geliştirici Hesabı İçin 12 Test Kullanıcısı / 14 Gün Kapalı Test Kontrol Listesi

Google Play Console bireysel hesaplarında üretime (Production) geçmeden önce aşağıdaki süreç zorunludur:

1. **Upload Keystore & Play App Signing:**
   - Play Console'da ilk kez `.aab` yüklerken **Google Play App Signing** seçeneğini etkinleştirin ("Google tarafından yönetilen anahtar kullanın").
   - Yerel yükleme anahtarınız (Upload Keystore): `%USERPROFILE%\.vezir-kible\vezir-kible-upload.keystore`
   - Şifre bilgileri: `%USERPROFILE%\.vezir-kible\upload-keystore-credentials.txt`
   - **Kritik Uyarı:** Bu iki dosyayı mutlaka güvenli bir harici diske/şifre yöneticisine yedekleyin; repo içine kesinlikle koymayın.
2. **Dahili Test (Internal Testing) — Ön Kontrol:**
   - `build\vezir-kible-v1.0.0.aab` dosyasını önce **Dahili Test** kanalına yükleyin.
   - Play Console **Pre-launch Report** sonuçlarında çökme/uyarı olmadığını doğrulayın.
3. **Kapalı Test (Closed Testing):**
   - Yeni bir Kapalı Test kanalı oluşturun (ör. `Closed Beta`).
   - En az **12 farklı Google hesabı** olan test kullanıcısını e-posta listesine ekleyin (yakınlarınız/arkadaşlarınız; 14 günden uzun süre kalacak şekilde **14–16 kişi** eklemek düşmelere karşı güvenlidir).
   - Katılım linkini (`Join on Android` / `Join on web`) test kullanıcılarına gönderin ve her birinin **"Tester ol" (Become a tester)** butonuna basıp Play Store'dan uygulamayı indirdiğinden emin olun.
   - **14 tam gün boyunca** en az 12 kullanıcının test programında aktif kalması gerekir; bu sürede en az 1 küçük güncelleme veya test geri bildirimi toplamak üretim başvurusunu hızlandırır.
4. **Üretim Erişimi Başvurusu (Production Access):**
   - 14. günün sonunda Play Console'daki anketi doldurun (test sürecinde kullanıcıların harita katmanlarını, pusula testini ve sokak hizasını denediğini net anlatın).
   - Onay geldikten sonra sürümü **Üretim (Production)** kanalına gönderin.
