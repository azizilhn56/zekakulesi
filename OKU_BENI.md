# Zeka Kulesi – Android / Google Play

## 1. Projeyi aç
Android Studio → **Open** → bu `ZekaKulesi` klasörünü seç. Gradle senkronizasyonu bitene kadar bekle.
Android Studio "AGP yükselt" derse kabul edebilirsin.

## 2. Paket adını kontrol et
`app/build.gradle` içindeki `applicationId "com.zekakulesi.oyun"` Play'de benzersiz olmalı ve
**yayınladıktan sonra değiştirilemez**. İstersen kendine göre değiştir (ör. `com.adin.zekakulesi`).

## 3. Telefonda dene
Telefonu USB ile bağla (geliştirici seçenekleri + USB hata ayıklama açık) → ▶ Run.

## 4. İmzalı AAB üret
Build → **Generate Signed App Bundle / APK** → *Android App Bundle* → **Create new** keystore.
- Keystore dosyasını ve şifreleri **güvenli bir yere yedekle**; kaybedersen güncelleme yüklemek zorlaşır.
- *release* seç → Create. Çıktı: `app/release/app-release.aab`

## 5. Play Console
1. **Uygulama oluştur** → ad: Zeka Kulesi, dil: Türkçe, Oyun, Ücretsiz.
2. **Mağaza girişi**: `store/` klasöründeki görseller
   - Uygulama simgesi: `play_icon_512.png` (512×512)
   - Öne çıkan grafik: `feature_graphic_1024x500.png`
   - Telefon ekran görüntüleri: `screenshot_*.png`
3. **Uygulama içeriği**:
   - Veri güvenliği: bkz. 8. bölüm (AdMob nedeniyle reklam kimliği toplanıyor).
   - Reklam: Var (bkz. 8. bölüm).
   - İçerik derecelendirme anketini doldur.
4. **Test → Kapalı test** sürümü oluştur, AAB'yi yükle.
   Yeni kişisel geliştirici hesaplarında, üretime çıkmadan önce kapalı testin belirli sayıda test
   kullanıcısıyla belirli bir süre yürütülmesi gerekiyor. Play Console'daki "Üretime erişim" sayfası güncel şartı gösterir.
5. Şartlar tamamlanınca **Üretim** sürümüne terfi ettir.

## 6. Gelir: AdMob reklamları (ÖNEMLİ)
Proje şu an Google'ın **test reklam kimlikleriyle** geliyor, bu yüzden gerçek gelir getirmez. Yayından önce:
1. admob.google.com → hesap aç → **Uygulama ekle** (Android, Play'deki uygulamanı bağla).
2. İki **reklam birimi** oluştur: `Ödüllü (Rewarded)` ve `Geçiş (Interstitial)`.
3. `app/build.gradle` içinde şu üç değeri kendi kimliklerinle değiştir:
   `admobAppId` (ca-app-pub-XXX~YYY), `REWARDED_ID`, `INTERSTITIAL_ID` (ca-app-pub-XXX/ZZZ).
4. AdMob → **Gizlilik ve mesajlaşma** → AB/İngiltere için **GDPR mesajı** oluştur ve yayınla
   (uygulama bu onay formunu kendisi gösteriyor, UMP SDK'sı entegre).
5. ⚠️ Kendi reklamlarına asla tıklama. Test ederken cihazını AdMob'da *test cihazı* olarak ekle, yoksa hesabın kapatılabilir.

## 7. Gelir: Uygulama içi satın alma
Play Console → **Para kazanma → Uygulama içi ürünler** → şu kimliklerle 3 ürün oluştur (kimlikler birebir aynı olmalı):

| Ürün kimliği | Tür | Önerilen fiyat (TR) |
|---|---|---|
| `remove_ads` | Tek seferlik, reklamsız + 15 ampul | ₺79,99 civarı |
| `bulbs_10`   | Tüketilebilir, 10 ampul | ₺19,99–24,99 |
| `bulbs_40`   | Tüketilebilir, 40 ampul | ₺49,99–59,99 |

Fiyatlar uygulamaya Play'den otomatik gelir. Test için Play Console → Ayarlar → **Lisans testi**'ne kendi Gmail'ini ekle,
böylece ücret ödemeden satın alma deneyebilirsin. Ürünler, uygulama en az bir test kanalına yüklendikten sonra görünür.

## 8. Play Console beyanları (reklam eklendiği için değişti)
- **Reklam içeriyor mu:** EVET.
- **Veri güvenliği:** AdMob, reklam kimliği ve cihaz/uygulama etkileşim verisi toplar. Google'ın
  "AdMob veri açıklaması" rehberindeki maddeleri işaretle. Satın alma bilgisini Google Play işler.
- **Gizlilik politikası:** artık şart. AdMob kullandığını ve Google'ın gizlilik politikasına link verdiğini belirt.
- **Hedef kitle:** 13 yaş altını seçersen reklam ayarları çok kısıtlanır. Genel kitle (13+) önerilir.

## Para kazanma tasarımı (kullanıcıyı boğmadan)
- **Banner yok.** Oyun ekranında hiç reklam yok.
- **Ödüllü reklamlar** tamamen isteğe bağlı: ipucu, günlük ödülü 2 katına çıkarma, level sonu +2 ampul, sonsuz modda devam, mağazada günde 5 ücretsiz ampul.
- **Geçiş reklamı** çok seyrek: ilk 6 level hiç yok, sonra en az 3 level VE 3 dakikada bir, sadece level aralarında.
  Kullanıcı az önce ödüllü reklam izlediyse sayaç sıfırlanır. Reklamsız paket alana hiç çıkmaz.
  Sıklığı değiştirmek için `index.html` → `maybeInterstitial` fonksiyonundaki 6 / 3 / 180000 değerleri.
- **Bağlayıcılık döngüsü:** günlük seri (7. gün büyük ödül) → ampul ekonomisi → sonsuz mod rekoru → yeni kademeler.

## Güncelleme yaparken
`assets/index.html` içinde değişiklik yap → `versionCode`'u 1 artır → yeni AAB üret → yükle.
