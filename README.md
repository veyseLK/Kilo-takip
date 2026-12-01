# Kilo Takip

Kişisel kullanım için Türkçe, çevrimdışı çalışan Android kilo takip uygulaması.
Ana ekran widget'ı, kalori/protein/lif kaydı, Health Connect'ten adım, egzersiz, tartı ve US Navy yağ oranı tahmini içerir.

## Kurulum
1. GitHub'da bu reponun **Releases** bölümündeki en yeni `KiloTakip-x.y.z.apk` dosyasını telefona indir.
2. Dosyayı aç. Telefon "bilinmeyen kaynak" izni isterse Chrome'a (veya Dosyalar'a) izin ver.
3. Uygulamayı aç, kurulum formunu doldur.
4. Bugün ekranında **Adımları bağla (Health Connect)** düğmesine bas ve adım iznini ver. İstersen atlayıp adımı elle girebilirsin.
5. Ana ekranda boş bir yere uzun bas → **Widget'lar** → **Kilo Takip**. Kenarlarından çekerek küçük, orta ya da büyük yap.

Her yeni APK aynı anahtarla imzalanır, eskisinin üstüne kurulur ve veriler korunur.

## Yedekleme
Ayarlar → Yedekleme → **Dışa aktar** bir JSON dosyası oluşturur. **Geri yükle** dosyayı doğrular, kaç kayıt olduğunu gösterir ve onay sonrası tek işlemde mevcut verinin yerine koyar.
Uygulama verileri Android'in otomatik bulut yedeğine dahil değildir.

## Hesaplamalar
- Dinlenme enerjisi: Mifflin–St Jeor. Olağan gün = dinlenme × aktivite katsayısı.
- Temel harcama = olağan gün − olağan adım sayısının yürüyüş kalorisi (iki kez saymamak için).
- Yürüyüş ≈ 0,5 × kg × km; mesafe = adım × adım uzunluğu (varsayılan boy × 0,415).
- Egzersiz (net) = max(0, MET − 1) × 3,5 × kg ÷ 200 × dakika, ya da cihazda görülen aktif kcal.
  Adım üreten egzersizde "telefon yanımdaydı" seçiliyse kalorisi adımlardan sayılır, ayrıca eklenmez.
- Tahmini açık = gün sonu harcama − alınan. Toplam açık yalnızca tamamlanmış günlerden; tamamlanan günün hesabı dondurulur.
- Trend kilo = son 7 günün tartı ortalaması. Hedef tarihi: son 28 günün tartılarına doğrusal trend (en az 6 tartı, 14 gün), eğimin ± standart hatasıyla tarih aralığı.
- Yağ oranı: US Navy çevre formülü (erkek: karın, boyun, boy; kadın: bel, kalça, boyun, boy).

Formüllerin birim testleri: `app/src/test/.../CalcTest.kt` (her derlemede GitHub Actions'ta çalışır).

## Kabul senaryoları (A56 üzerinde)
- Health Connect izni verildiğinde adımların gelmesi
- 88 kg · 0,71 m · 6.000 adım → ≈4,26 km, ≈187 kcal (olağan 3.000 adımın ≈94 kcal'ı zaten temelde)
- Telefonla yapılan yürüyüş bandı seansının iki kez sayılmaması
- Bisiklet egzersizinin açığı artırması
- Gece yarısında widget gününün değişmesi
- Eksik (tamamlanmamış) yeme kaydının toplam açığa girmemesi
- APK güncellemesinde verinin korunması
