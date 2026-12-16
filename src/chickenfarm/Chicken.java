package chickenfarm;

import java.util.concurrent.locks.Condition;

/**
 * Bir tavuk = bağımsız bir iş parçacığı (gerçek zamanlı sistemdeki görev / task).
 *
 * Ders notu (Hafta 6-7): Thread sınıfından türetilip run() metodu yazılır,
 * start() ile başlatılır (Robot Arm örneğindeki "Control extends Thread" gibi).
 *
 * Döngü: ACIKTI -> (yemlik verilene kadar bekle) -> YİYOR -> (bitene ya da kovulana kadar)
 *        -> TOK -> (tokluk bitene kadar) -> ACIKTI ...
 *
 * Gerçek zamanlı görev modeliyle eşleşme (Hafta 12):
 *   C (tam doyma süresi)  ~ Ci : hesaplama süresi (kaynağı kullanma süresi)
 *   S (ölüm eşiği)        ~ Di : göreli deadline
 *   acıktığı an           ~ t_release (görevin tetiklenmesi)
 *   Yemlik (3 yer)        ~ paylaşılan kaynak / işlemci
 *
 * Tavuk kendi durum alanlarına kendisi dokunmaz; tüm durum geçişleri
 * FeederMonitor içinde, monitörün kilidi altında yapılır (Hafta 8-9: monitör =
 * paylaşılan veri + onu değiştiren işlemler tek modülde, karşılıklı dışlamalı).
 * Tavuk thread'i sadece monitörün metotlarında kendi Condition'ı üzerinde bekler.
 *
 * Aşağıdaki durum alanları SADECE monitör kilidi tutulurken okunur/yazılır.
 */
public class Chicken extends Thread {

    // ---- Sabit zaman parametreleri (saniye) ----
    private final int id;
    private final int c; // tam doyma süresi
    private final int t; // tam tok kalma süresi
    private final int s; // açlık dayanma süresi (göreli deadline)

    /** Bu tavuğa ait koşul değişkeni (monitörün kilidinden üretilir). */
    private final Condition cond;
    private final FeederMonitor feeder;

    // ---- Dinamik durum (monitör kilidi ile korunur) ----
    ChickenState state = ChickenState.HUNGRY;
    int hungrySince;         // acıktığı an (t_release)
    int absDeadline;         // mutlak deadline = hungrySince + S
    boolean admitted = true; // kabul kontrolünde 'garanti' listesine alındı mı
    int seatedAt = -1;       // yemliğe oturduğu an
    int finishAt = -1;       // kesilmezse doyacağı an = seatedAt + C
    int fullSince;           // tokluğun başladığı an
    int fullUntil;           // tokluğun bittiği an (= yeniden acıkma anı)
    int lastFullDuration;    // son tokluk süresi (tam yemekte T, kovulunca T_yeni)
    double lastMealFraction; // son öğünde yenen oran (yenen süre / C)
    int deathTime = -1;

    // ---- İstatistikler (rapor için) ----
    int completedMeals;
    int preemptedCount;
    int minSlack = Integer.MAX_VALUE; // oturduğu anda deadline'a kalan en az süre

    /**
     * @throws ChickenParameterException C, T veya S pozitif değilse (Hafta 5: geçersiz
     *         verinin nesneye girmesini engelleme)
     */
    public Chicken(int id, int c, int t, int s, FeederMonitor feeder) throws ChickenParameterException {
        super("Tavuk-" + id);
        if (c <= 0) throw new ChickenParameterException(id, "C", c);
        if (t <= 0) throw new ChickenParameterException(id, "T", t);
        if (s <= 0) throw new ChickenParameterException(id, "S", s);
        this.id = id;
        this.c = c;
        this.t = t;
        this.s = s;
        this.feeder = feeder;
        this.cond = feeder.newCondition();
        // Daemon thread: program kapanırken tavuk thread'leri programın kapanmasını engellemez
        // (Hafta 6-7: setDaemon, start()'tan önce çağrılmalıdır)
        setDaemon(true);
    }

    @Override
    public void run() {
        try {
            while (!feeder.isFinished()) {
                ChickenState current = feeder.stateOf(this);
                switch (current) {
                    case HUNGRY:
                        // Yemlik talebi: EDF kuyruğunda yer verilene ya da ölene kadar bloklanır
                        feeder.waitForSeat(this);
                        break;
                    case EATING:
                        // C süresi dolana ya da daha acil bir tavuk tarafından kovulana kadar yer
                        feeder.eat(this);
                        break;
                    case FULL:
                        // Tokluk süresi boyunca bekler, bitince acıkır
                        feeder.rest(this);
                        break;
                    case DEAD:
                    default:
                        return; // ölü tavuğun thread'i sonlanır; diğerleri çalışmaya devam eder
                }
            }
        } catch (InterruptedException e) {
            // Hafta 6-7: bekleyen thread'e interrupt() gelirse InterruptedException fırlatılır.
            // Simülasyon kapatılırken tavuk thread'i burada düzgünce sonlanır.
            System.out.println(getName() + " kesinti aldı, sonlanıyor.");
        }
    }

    // ---- Erişimciler ----
    public int getChickenId() {
        return id;
    }

    public int getC() {
        return c;
    }

    public int getT() {
        return t;
    }

    public int getS() {
        return s;
    }

    Condition getCond() {
        return cond;
    }

    @Override
    public String toString() {
        return "Tavuk " + id;
    }
}
