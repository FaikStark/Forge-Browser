# Forge Browser

<img src="docs/logo.png" width="140" alt="Forge Browser">

Yerel (native) Android tarayıcı. **[APK indir](https://github.com/FaikStark/forge-browser/releases/latest/download/ForgeBrowser.apk)**

## Özellikler
- Sekmeler, gizli sekme, uyuyan sekmeler (RAM sınırı)
- Reklam ve izleyici engelleyici (site bazında kapatılabilir)
- 6 hazır arama motoru + kendi motorunu ekleme
- Şifrelenmiş kasa, Chrome/Edge/Brave/Firefox CSV içe aktarma, güçlü şifre üretme
- Yer imleri, geçmiş, indirme, sayfada bul, masaüstü sitesi, PDF kaydetme
- 5 tema rengi

## Windows (masaüstü + USB)
Kod `desktop/` klasöründe. Actions > Windows çalışmasından `ForgeBrowser-Windows` indirilir ve kurulur.
USB için: Menü > USB Kurulum. USB sürümünde veriler USB'de kalır; şifreler ve geçmiş kopyalanmaz.

## Yayınlama (bir kez)
1. GitHub'da herkese açık `forge-browser` deposu aç ve bu dosyaları yükle (`.github` klasörü dahil).
2. Settings > Secrets and variables > Actions: `KEYSTORE_B64` ve `KEYSTORE_PASS` ekle (ayrı verilen gizli dosyadan).
3. Actions > APK > Run workflow. İmzalı APK "Releases" bölümünde yayınlanır.
4. İndirme sayfası için: Settings > Pages > main dalı, `/docs` klasörü.

İmza anahtarını **asla depoya yükleme** ve kaybetme: kaybolursa güncelleme yayınlayamazsın.
