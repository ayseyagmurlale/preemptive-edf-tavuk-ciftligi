# Preemptive EDF Tavuk Çiftliği Simülasyonu

BIM321 Gerçek Zamanlı Programlama — Proje Ödevi · Ayşe Yağmur Lale (030124028) · İstanbul Sabahattin Zaim Üniversitesi, 2026–2027 Güz

![Mimari](docs/mimari.png)

Gerçek Zamanlı Programlama dersi proje ödevi. Java 8 ve üstü ile çalışır, harici kütüphane gerekmez.

## Çalıştırma

**IntelliJ / NetBeans / Eclipse:** `src` klasörünü kaynak klasörü olarak açın, `chickenfarm.Main` sınıfını çalıştırın.

**Komut satırı (Windows):** `calistir.bat` dosyasına çift tıklayın.

**Komut satırı (elle):**
```
javac -encoding UTF-8 -d out src/chickenfarm/*.java src/chickenfarm/gui/*.java
java -cp out chickenfarm.Main
```

Ek seçenekler:
- `java -cp out chickenfarm.Main --hiz 3` : arayüz 3 kat hızlı çalışır (deneme için; sonuçlar değişmez)
- `java -cp out chickenfarm.Main --konsol` : arayüzsüz çalışır, iki veri setini de koşar, grafik ve CSV'leri `cikti/` klasörüne yazar

Arayüzde üstteki listeden veri setini (orijinal / S0=10, S2=11, S8=12) seçip **Simülasyonu Başlat**'a basın. 90 saniye sonunda grafik penceresi açılır; grafik PNG olarak ve saniyelik doygunluk verisi CSV olarak `cikti/` klasörüne de kaydedilir.

## Sınıflar

| Dosya | Görevi |
|---|---|
| `Chicken.java` | Her tavuk bir `Thread`. ACIKTI → YİYOR → TOK döngüsünde monitörde bloklanır. |
| `FeederMonitor.java` | Yemlik (kapasite 3) + EDF çizelgeleyici. `ReentrantLock` ve tavuk başına bir `Condition`. Kesinti (preemption), orantılı tokluk ve ölüm kuralları burada. |
| `EdfComparator.java` | EDF kuralı: mutlak deadline'ı en yakın olan önce (`Comparator` arayüzünü uygular). |
| `ChickenParameterException.java` | Geçersiz C/T/S değeri için özel istisna. |
| `ChickenState.java` | YİYOR / TOK / ACIKTI / ÖLÜ durumları, etiket ve renkleri. |
| `SimClock.java` | Simülasyon saati (1 sn hassasiyet). |
| `Simulation.java` | Thread'leri başlatır; saat thread'i her saniye monitörü ilerletir ve kayıt alır. |
| `SatietyRecorder.java` | Her tavuğun saniyelik doygunluk yüzdesini kaydeder, CSV'ye yazar. |
| `ChickenView.java` | Arayüzün okuduğu değişmez anlık görüntü. |
| `DataSet.java` | Ödevdeki iki test veri seti. |
| `gui/FarmFrame.java` | Ana pencere: 10 tavuk paneli, yemlik ve EDF kuyruğu, olay günlüğü. |
| `gui/ChickenPanel.java` | Tavuk paneli: renkli durum + 3 ilerleme çubuğu (yeme, tokluk, ölüm eşiği). |
| `gui/SatietyChartPanel.java` | 90 saniyelik zaman / doygunluk çizgi grafiği (Java2D). |

## Varsayımlar

- t = 0 anında tüm tavuklar aç başlar (deadline = S).
- Kesintide karşılaştırma mutlak deadline ile yapılır (ödevdeki kural): kuyruğun başındaki tavuğun deadline'ı, yemlikte deadline'ı en uzak olan tavuğunkinden kesin olarak küçükse o tavuk kovulur.
- Kovulan tavuk: T_yeni = T × (yenen süre / C), en yakın tam saniyeye yuvarlanır.
- Açlık süresi tam sıfıra ulaştığı saniyede tavuk ölür (aynı saniyede yer açılsa bile).
- Her saniyedeki olaylar sabit sırayla işlenir: doyanlar kalkar → acıkanlar kuyruğa girer → deadline'ı dolanlar ölür → boş yerler EDF ile dolar → kesinti. Bu yüzden sonuçlar thread'lerin uyanma sırasından bağımsızdır; her çalıştırmada aynı çıkar.

## Zorlu senaryo taktiği: Kabul kontrolü

Arayüzdeki **Kabul kontrolü** kutusu işaretlenirse, simülasyon başında her tavuğun yemliğe ihtiyacı u = C / (C + T) hesaplanır. İhtiyacı en küçük tavuklar, toplam 3'ü (yemlik kapasitesi) geçmeyecek kadar "garanti listesine" alınır. Listedekiler her zaman önce yer; listede olmayanlar sadece boş yer varsa yer ve kovulmada ilk onlar seçilir. Toplam ihtiyaç 3'ün altındaysa herkes listeye girer ve davranış saf EDF ile aynıdır (orijinal ve değiştirilmiş veri setlerinde sonuç değişmez).

Hocanın veri setinde (toplam ihtiyaç ≈ 6,3) hayatta kalan tavuk sayısı saf EDF'de 3, kabul kontrolüyle 5'tir.

## Zorlu senaryo taktiği 2: Bütçe denetimi (dengeli besleme)

Arayüzdeki **Bütçe denetimi (dengeli besleme)** kutusu işaretlenirse tavuk tam doymak (C saniye) yerine yaklaşık 1 saniye tok kalacak kadar yer: x = tavan(C / T) saniye (en fazla C). Sonra yerini kendisi bırakır ve yediği oranda tok kalır (T_yeni = T × x / C, kovulma kuralıyla aynı). Yemlik daha sık el değiştirir, tavuklar sınır değerlere yaklaşmaz.

| Veri seti | Saf EDF | Kabul kontrolü | Bütçe denetimi |
|---|---|---|---|
| Orijinal | 10 | 10 | 10 |
| Değiştirilmiş | 8 | 8 | 10 |
| Zorlu (lab) | 3 | 5 | 7 |

(Tablodaki sayılar 90 saniye sonunda hayatta kalan tavuk sayısıdır.)

## Grafikler

| Zorlu set — saf EDF | Zorlu set — bütçe denetimi |
|---|---|
| ![](docs/grafik_zorlu_saf_edf.png) | ![](docs/grafik_zorlu_butce.png) |

Diğer grafikler `docs/` klasöründedir.

> Not: Bütçe denetiminin aşırı yükün kök nedenini çözmediği, görev modelini değiştirdiği proje raporunda (Bölüm 5.3) ayrıntılı olarak tartışılmıştır.
