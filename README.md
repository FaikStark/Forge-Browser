# Forge Browser

<img src="docs/logo.png" width="140" alt="Forge Browser">

Android ve Windows için tarayıcı.

## İndir
| Platform | Bağlantı |
|---|---|
| **Windows** 10/11 (64 bit) | **[ForgeBrowser-Kurulum.exe indir](https://github.com/FaikStark/Forge-Browser/releases/download/windows/ForgeBrowser-Kurulum.exe)** |
| **Android** 8+ | **[ForgeBrowser.apk indir](https://github.com/FaikStark/Forge-Browser/releases/download/android/ForgeBrowser.apk)** |

Tüm sürümler: [Releases](https://github.com/FaikStark/Forge-Browser/releases)

Windows uyarısı çıkarsa: **Ek bilgi > Yine de çalıştır** (kurulum dosyası henüz imzalı değil).

## Özellikler
- Sekmeler, gizli sekme, uyuyan sekmeler (RAM sınırı)
- Reklam ve izleyici engelleyici (site bazında kapatılabilir)
- 6 hazır arama motoru + kendi motorunu ekleme
- Şifrelenmiş kasa, Chrome/Edge/Brave/Firefox CSV içe aktarma, güçlü şifre üretme
- Yer imleri, geçmiş, indirme, sayfada bul, masaüstü sitesi, PDF kaydetme
- 7 tema rengi

## Android 1.1 yenilikleri
- Yeni sekme: saat, arka plan resmi, düzenlenebilir kısayollar
- Eklentiler + Geliştirici modu (bilgisayarla aynı dosya biçimi)
- Çalışma alanları, bölünmüş ekran, komut çubuğu, panik düğmesi
- Karanlık mod, okuma modu, çeviri, küçük video penceresi, tam sayfa ekran görüntüsü
- Parmak izi / PIN ile uygulama kilidi, sahte site uyarısı
- YouTube bildirimleri, telefon ↔ PC bağlantı gönderme, mini oyun

## Windows 1.1.0 yenilikleri
- Yeni sekme: saat, arama, düzenlenebilir kısayollar, hazır ya da kendi arka plan resmin
- **Eklentiler + Geliştirici modu:** JavaScript/CSS ile kendi eklentini yaz, dosya olarak paylaş (Menü > Eklentiler)
- GX Kontrol: bellek sınırı, işlemci frenleyici, internet hızı sınırı
- Kenar çubuğu (WhatsApp, Telegram, Discord, YouTube Music, Instagram) ve çalışma alanları
- Bölünmüş ekran, komut çubuğu (Ctrl+K), fare hareketleri, panik düğmesi (Ctrl+Shift+X)
- Karanlık mod, okuma modu, çeviri, küçük video penceresi, tam sayfa ekran görüntüsü
- Sahte site uyarısı, YouTube bildirimleri, mini oyun, güncelleme denetimi

## Windows (masaüstü + USB)
Kod `desktop/` klasöründe. Actions > Windows çalışmasından `ForgeBrowser-Windows` indirilir ve kurulur.
USB için: Menü > USB Kurulum. USB sürümünde veriler USB'de kalır; şifreler ve geçmiş kopyalanmaz.

## Yayınlama (bir kez)
1. GitHub'da herkese açık `forge-browser` deposu aç ve bu dosyaları yükle (`.github` klasörü dahil).
2. Settings > Secrets and variables > Actions: `KEYSTORE_B64` ve `KEYSTORE_PASS` ekle (ayrı verilen gizli dosyadan).
3. Actions > APK > Run workflow. İmzalı APK "Releases" bölümünde yayınlanır.
4. İndirme sayfası için: Settings > Pages > main dalı, `/docs` klasörü.

İmza anahtarını **asla depoya yükleme** ve kaybetme: kaybolursa güncelleme yayınlayamazsın.
