package chickenfarm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * YEMLİK = paylaşılan kaynak + EDF çizelgeleyici (monitör).
 *
 * <h3>Neden monitör? (Hafta 8-9)</h3>
 * Semaforlarda paylaşılan veri ile semafor ayrı durur; bir Wait/Signal unutulursa sistem kilitlenir
 * ve semafor kuyruğu önceliği bilmez. Monitörde ise paylaşılan veri sınıfın içinde gizlidir (private),
 * dışarıdan sadece metotlar görünür ve her metot kilit altında çalışır. Ayrıca bekleme sırasını
 * biz belirleriz: yemliği FIFO'ya göre değil EDF'ye göre dağıtırız.
 *
 * <h3>Senkronizasyon</h3>
 * <ul>
 *   <li>Tüm paylaşılan durum (bekleme kuyruğu, yemlikteki tavuklar, tavukların durum alanları)
 *       tek bir {@link ReentrantLock} ile korunur. Kilidin dışında hiçbir thread bu veriye dokunmaz.</li>
 *   <li>Her tavuğun kendine ait bir {@link Condition} değişkeni vardır (Hafta 8-9: Lock ile
 *       notFull/notEmpty gibi istenildiği kadar koşul kuyruğu açılabilir). Böylece monitör
 *       notifyAll/signalAll ile herkesi uyandırmak yerine (thundering herd) yalnızca durumu
 *       değişen tavuğu hedefli uyandırır (yemliğe alındı / kovuldu / doydu / öldü).</li>
 *   <li>Tavuklar beklerken {@code awaitNanos} ile kendi bir sonraki zaman olaylarına
 *       (deadline, doyma anı, acıkma anı) kadar zaman aşımlı bekler (Hafta 8-9: POSIX'teki
 *       pthread_cond_timedwait'in Java karşılığı; meşgul bekleme / busy waiting yapılmaz). Uyanan thread,
 *       {@link #advanceTo(int)} ile o ana kadar biriken olayları işler.</li>
 * </ul>
 *
 * <h3>Zaman modeli</h3>
 * Tüm parametreler tam saniye olduğundan olaylar tam saniyelerde gerçekleşir.
 * {@link #advanceTo(int)} geçmişte işlenmemiş her saniyeyi sırayla bir kez işler
 * ({@link #processInstant(int)}). Bu sayede kararlar thread'lerin hangi sırayla
 * uyandığından bağımsızdır (deterministik) ve her çalıştırmada aynı sonuç alınır.
 *
 * <h3>Her saniyede işlem sırası</h3>
 * 1) Yemeğini bitiren tavuklar kalkar (tam tokluk: T).
 * 2) Tokluğu biten tavuklar acıkır (deadline = şimdi + S), EDF kuyruğuna girer.
 * 3) Deadline'ı gelen bekleyen tavuklar ölür.
 * 4) Boş yerler EDF sırasıyla (deadline'ı en yakın olan önce) doldurulur.
 * 5) Kesinti (preemption): yemlik doluysa ve kuyruğun başındaki tavuğun deadline'ı yemlikteki
 *    en rahat tavuğunkinden (en uzak deadline) daha yakınsa, o tavuk kovulur.
 */
public class FeederMonitor {

    /** Yemlikte aynı anda yiyebilecek tavuk sayısı. */
    public static final int CAPACITY = 3;

    /** EDF sırası: mutlak deadline'ı en yakın olan önce; eşitlikte küçük id. */
    private static final EdfComparator EDF_ORDER = new EdfComparator();

    /** Olay dinleyicisi (konsol / arayüz günlüğü). */
    public interface EventListener {
        void onEvent(int time, String message);
    }

    /*
     * Hafta 8-9: "Lock lock = new ReentrantLock();" ile açık (explicit) kilit.
     * true parametresi adil (fair) kilit demektir: kilidi bekleyen thread'ler FIFO sırasıyla
     * kilidi alır, hiçbir tavuk thread'i kilit kuyruğunda sonsuza kadar bekletilmez (starvation yok).
     */
    private final ReentrantLock lock = new ReentrantLock(true);
    private final SimClock clock;
    private final int duration;

    private final List<Chicken> chickens = new ArrayList<>();
    /** Yemlik bekleyen (ACIKTI) tavuklar — EDF öncelik kuyruğu (ready queue). */
    private final PriorityQueue<Chicken> readyQueue = new PriorityQueue<>(EDF_ORDER);
    /** Şu an yemlikte yiyen tavuklar (en fazla CAPACITY). */
    private final List<Chicken> eating = new ArrayList<>(CAPACITY);

    private final List<EventListener> listeners = new ArrayList<>(); // simülasyon başlamadan eklenir

    private int processedUntil = -1; // işlenmiş son saniye
    /** Dengeli besleme: her öğünde hedeflenen tokluk süresi (sn). 0 = kapalı (tavuk C süresi boyunca tam doyar). */
    private int portionTarget = 0;
    private boolean finished = false;

    public FeederMonitor(SimClock clock, int durationSeconds) {
        this.clock = clock;
        this.duration = durationSeconds;
    }

    // =====================================================================
    //  Kurulum
    // =====================================================================

    Condition newCondition() {
        return lock.newCondition();
    }

    /** Tavuğu sisteme ekler. Başlangıçta tüm tavuklar t=0 anında acıkmış kabul edilir. */
    public void addChicken(Chicken ch) {
        lock.lock();
        try {
            ch.state = ChickenState.HUNGRY;
            ch.hungrySince = 0;
            ch.absDeadline = ch.getS();
            chickens.add(ch);
            readyQueue.add(ch);
        } finally {
            lock.unlock();
        }
    }

    public void addListener(EventListener l) {
        lock.lock();
        try {
            listeners.add(l);
        } finally {
            lock.unlock();
        }
    }

    public List<Chicken> getChickens() {
        return chickens;
    }

    // =====================================================================
    //  Tavuk thread'lerinin çağırdığı bloklayan metotlar
    // =====================================================================

    /** ACIKTI durumundaki tavuk: yemliğe alınana (YİYOR) ya da ölene (ÖLÜ) kadar bekler. */
    public void waitForSeat(Chicken ch) throws InterruptedException {
        awaitWhile(ch, ChickenState.HUNGRY);
    }

    /** YİYOR durumundaki tavuk: doyana ya da kovulana kadar (her ikisinde de TOK olur) bekler. */
    public void eat(Chicken ch) throws InterruptedException {
        awaitWhile(ch, ChickenState.EATING);
    }

    /** TOK durumundaki tavuk: tokluk süresi bitip acıkana kadar bekler. */
    public void rest(Chicken ch) throws InterruptedException {
        awaitWhile(ch, ChickenState.FULL);
    }

    /**
     * Ortak bekleme döngüsü (klasik monitör kalıbı: while(koşul) await).
     * Hafta 8-9 BoundedBuffer örneğindeki "while (numberInBuffer == size) wait();" ile aynı fikir:
     * uyanan thread koşulu MUTLAKA tekrar kontrol eder.
     * Tavuk, durumu değişene kadar kendi Condition'ında bekler. Bekleme, tavuğun
     * kendi bir sonraki zaman olayına kadar zaman aşımlıdır; zaman aşımında ya da
     * sinyal geldiğinde zamanı ilerletip koşulu tekrar kontrol eder (spurious wakeup'a karşı güvenli).
     */
    private void awaitWhile(Chicken ch, ChickenState waitingState) throws InterruptedException {
        lock.lock();
        try {
            while (!finished && ch.state == waitingState) {
                advanceTo(Math.min(clock.currentSecond(), duration));
                if (finished || ch.state != waitingState) {
                    break;
                }
                int wakeAt = Math.min(nextEventTime(ch), duration);
                long nanos = clock.nanosUntil(Math.max(wakeAt, processedUntil + 1));
                ch.getCond().awaitNanos(Math.max(nanos, TimeUnit.MILLISECONDS.toNanos(1)));
            }
        } finally {
            lock.unlock();
        }
    }

    /** Tavuğun kendi durumu için beklediği bir sonraki olay anı. */
    private int nextEventTime(Chicken ch) {
        switch (ch.state) {
            case HUNGRY:
                return ch.absDeadline;   // ölüm anı
            case EATING:
                return ch.finishAt;      // doyma anı
            case FULL:
                return ch.fullUntil;     // acıkma anı
            default:
                return processedUntil + 1;
        }
    }

    // =====================================================================
    //  Zamanı ilerletme ve çizelgeleme (scheduler) — sadece kilit altında
    // =====================================================================

    /** Saat thread'i tarafından her saniye çağrılır. */
    public void tick(int second) {
        lock.lock();
        try {
            advanceTo(second);
        } finally {
            lock.unlock();
        }
    }

    /** Henüz işlenmemiş tüm saniyeleri sırayla işler. Kilit tutulurken çağrılmalı. */
    private void advanceTo(int second) {
        for (int now = processedUntil + 1; now <= second; now++) {
            processInstant(now);
            processedUntil = now;
        }
    }

    /** Tek bir saniyedeki tüm olayları sabit sırayla işler. */
    private void processInstant(int now) {
        // 1) Yemeğini tamamlayanlar kalkar
        for (Chicken ch : new ArrayList<>(eating)) {
            if (ch.finishAt <= now) {
                eating.remove(ch);
                int ate = now - ch.seatedAt;
                if (ate >= ch.getC()) {
                    ch.completedMeals++;
                    startFull(ch, now, ch.getT(), 1.0);
                    emit(now, ch + " tam doydu (C=" + ch.getC() + " sn yedi), " + ch.getT() + " sn tok kalacak.");
                } else {
                    // Dengeli besleme: tavuk porsiyonunu yedi ve yerini kendisi bıraktı
                    int newFull = (int) Math.round(ch.getT() * (ate / (double) ch.getC()));
                    startFull(ch, now, newFull, ate / (double) ch.getC());
                    emit(now, ch + " porsiyonunu yedi (" + ate + "/" + ch.getC() + " sn), "
                            + newFull + " sn tok kalacak, yerini bıraktı.");
                }
                ch.getCond().signal();
            }
        }

        // 2) Tokluğu bitenler acıkır ve EDF kuyruğuna girer
        for (Chicken ch : chickens) {
            if (ch.state == ChickenState.FULL && ch.fullUntil <= now) {
                becomeHungry(ch, now);
                emit(now, ch + " ACIKTI. Mutlak deadline = " + ch.absDeadline + ". sn");
                ch.getCond().signal();
            }
        }

        // 3) Deadline'ı dolan bekleyenler ölür (deadline miss). Sistem durmaz.
        for (Chicken ch : new ArrayList<>(readyQueue)) {
            if (ch.absDeadline <= now) {
                readyQueue.remove(ch);
                ch.state = ChickenState.DEAD;
                ch.deathTime = now;
                emit(now, "!!! " + ch + " AÇLIKTAN ÖLDÜ (deadline " + ch.absDeadline + " kaçırıldı).");
                ch.getCond().signal();
            }
        }

        // 4) Boş yerleri EDF sırasıyla doldur
        while (eating.size() < CAPACITY && !readyQueue.isEmpty()) {
            seat(readyQueue.poll(), now);
        }

        // 5) Kesinti (preemption) — Hafta 12: yüksek öncelikli görev hazır olunca
        //    çalışan düşük öncelikli görev hemen durdurulur. EDF'de öncelik = deadline yakınlığı.
        while (!readyQueue.isEmpty() && eating.size() == CAPACITY) {
            Chicken urgent = readyQueue.peek();
            Chicken relaxed = mostRelaxedEater();
            if (shouldPreempt(urgent, relaxed)) {
                readyQueue.poll();
                preempt(relaxed, now, urgent);
                seat(urgent, now);
            } else {
                break; // kuyruğun başı bile kimseyi kovamıyorsa, diğerleri de kovamaz
            }
        }
    }

    /**
     * Kovma kararı. Saf EDF'de: bekleyenin deadline'ı yemliktekinden kesin olarak küçükse.
     * Kabul kontrolü açıksa ek olarak: garanti listesindeki tavuk, listede olmayanı her zaman kovabilir;
     * listede olmayan tavuk ise garanti listesindekini asla kovamaz.
     */
    private boolean shouldPreempt(Chicken urgent, Chicken relaxed) {
        if (urgent.admitted != relaxed.admitted) {
            return urgent.admitted;
        }
        return urgent.absDeadline < relaxed.absDeadline;
    }

    /**
     * KABUL KONTROLÜ (admission control) — Hafta 12'deki aşırı yük çözümü.
     * Her tavuğun yemliğe uzun vadeli ihtiyacı u = C / (C + T) kadardır (bir döngüde C süre yer, T süre tok kalır).
     * Toplam ihtiyaç yemlik kapasitesini (3) aşıyorsa herkesi kurtarmak imkânsızdır ve EDF domino etkisiyle
     * çöker. Bu durumda ihtiyacı en küçük tavuklardan başlanarak, toplam kapasiteyi aşmayacak kadar tavuk
     * "garanti" listesine alınır. Listede olmayanlar sistemden atılmaz; sadece boş yer varsa yer, garanti
     * listesindeki biri acıkınca ilk onlar kovulur (best-effort).
     * @return garanti listesine alınan tavuk sayısı
     */
    public int applyAdmissionControl() {
        lock.lock();
        try {
            List<Chicken> sorted = new ArrayList<>(chickens);
            Collections.sort(sorted, new java.util.Comparator<Chicken>() {
                @Override
                public int compare(Chicken a, Chicken b) {
                    int c = Double.compare(utilization(a), utilization(b));
                    return c != 0 ? c : Integer.compare(a.getChickenId(), b.getChickenId());
                }
            });
            double total = 0;
            int count = 0;
            StringBuilder list = new StringBuilder();
            for (Chicken ch : sorted) {
                double u = utilization(ch);
                ch.admitted = total + u <= CAPACITY;
                if (ch.admitted) {
                    total += u;
                    count++;
                    list.append(ch.getChickenId()).append(' ');
                }
            }
            // kuyruk sıralaması 'admitted' alanına bağlı olduğu için kuyruğu yeniden kur
            List<Chicken> waiting = new ArrayList<>(readyQueue);
            readyQueue.clear();
            readyQueue.addAll(waiting);
            emit(0, "Kabul kontrolü: garanti listesi = [ " + list + "] (toplam ihtiyaç "
                    + String.format("%.2f", total) + " / " + CAPACITY + ")");
            return count;
        } finally {
            lock.unlock();
        }
    }

    private static double utilization(Chicken ch) {
        return ch.getC() / (double) (ch.getC() + ch.getT());
    }

    /** Yemlikteki en rahat tavuk: mutlak deadline'ı en uzak olan (eşitlikte büyük id). */
    private Chicken mostRelaxedEater() {
        Chicken best = null;
        for (Chicken ch : eating) {
            if (best == null || EDF_ORDER.compare(ch, best) > 0) {
                best = ch;
            }
        }
        return best;
    }

    /**
     * BÜTÇE DENETİMİ (Execution-Time Enforcement / Policing) — Hafta 12: domino etkisine karşı
     * her görevin bir tetiklenmede kaynağı ne kadar kullanacağı sınırlanır.
     * Bir oturuşta yemlikte kalınacak süre (tavuğun bütçesi).
     * Kapalıyken C (tam doyma). Açıkken tavuk, yaklaşık portionTarget saniye tok kalmaya yetecek kadar yer:
     * x = tavan(hedef × C / T), en fazla C. Böylece her tavuk her öğünde benzer tokluk kazanır.
     */
    private int mealLength(Chicken ch) {
        if (portionTarget <= 0) {
            return ch.getC();
        }
        int x = (int) Math.ceil(portionTarget * ch.getC() / (double) ch.getT());
        return Math.max(1, Math.min(ch.getC(), x));
    }

    /** Dengeli beslemeyi açar (hedef > 0) ya da kapatır (0). Simülasyon başlamadan çağrılmalı. */
    public void setPortionTarget(int seconds) {
        lock.lock();
        try {
            portionTarget = Math.max(0, seconds);
        } finally {
            lock.unlock();
        }
    }

    private void seat(Chicken ch, int now) {
        ch.state = ChickenState.EATING;
        ch.seatedAt = now;
        ch.finishAt = now + mealLength(ch);
        ch.minSlack = Math.min(ch.minSlack, ch.absDeadline - now);
        eating.add(ch);
        emit(now, ch + " yemliğe girdi (deadline'a " + (ch.absDeadline - now) + " sn kalmıştı). "
                + "Yemlik: " + eatingIds());
        ch.getCond().signal();
    }

    /**
     * Kovulma: tavuk yediği yemi kaybetmez. Yemlikte kaldığı sürenin C'ye oranı kadar
     * tokluk kazanır: T_yeni = T * (yenen süre / C), en yakın tam saniyeye yuvarlanır.
     */
    private void preempt(Chicken victim, int now, Chicken byWhom) {
        eating.remove(victim);
        victim.preemptedCount++;
        int ateSeconds = now - victim.seatedAt;
        int newFull = (int) Math.round(victim.getT() * (ateSeconds / (double) victim.getC()));
        if (newFull <= 0) {
            // Hiç yiyemeden kovuldu: tokluk kazanmadı, eski deadline'ı ile kuyruğa geri döner.
            victim.state = ChickenState.HUNGRY;
            readyQueue.add(victim);
            emit(now, victim + " KOVULDU (yerine " + byWhom + ", deadline " + byWhom.absDeadline
                    + " < " + victim.absDeadline + "). Hiç yiyemedi, kuyruğa geri döndü.");
        } else {
            startFull(victim, now, newFull, ateSeconds / (double) victim.getC());
            emit(now, victim + " KOVULDU (yerine " + byWhom + ", deadline " + byWhom.absDeadline
                    + " < " + victim.absDeadline + "). " + ateSeconds + "/" + victim.getC()
                    + " sn yedi -> T_yeni = " + newFull + " sn.");
        }
        victim.getCond().signal();
    }

    private void startFull(Chicken ch, int now, int fullDuration, double mealFraction) {
        ch.state = ChickenState.FULL;
        ch.fullSince = now;
        ch.fullUntil = now + fullDuration;
        ch.lastFullDuration = fullDuration;
        ch.lastMealFraction = mealFraction;
    }

    private void becomeHungry(Chicken ch, int now) {
        ch.state = ChickenState.HUNGRY;
        ch.hungrySince = now;
        ch.absDeadline = now + ch.getS();
        readyQueue.add(ch);
    }

    private String eatingIds() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < eating.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(eating.get(i).getChickenId());
        }
        return sb.append("]").toString();
    }

    private void emit(int time, String msg) {
        for (EventListener l : listeners) {
            l.onEvent(time, msg);
        }
    }

    // =====================================================================
    //  Bitirme ve okuma (snapshot) metotları
    // =====================================================================

    /** Simülasyonu bitirir; bekleyen tüm tavuk thread'lerini uyandırır. */
    public void finish() {
        lock.lock();
        try {
            finished = true;
            for (Chicken ch : chickens) {
                ch.getCond().signalAll();
            }
        } finally {
            lock.unlock();
        }
    }

    public boolean isFinished() {
        lock.lock();
        try {
            return finished;
        } finally {
            lock.unlock();
        }
    }

    public ChickenState stateOf(Chicken ch) {
        lock.lock();
        try {
            return ch.state;
        } finally {
            lock.unlock();
        }
    }

    public int getProcessedUntil() {
        lock.lock();
        try {
            return processedUntil;
        } finally {
            lock.unlock();
        }
    }

    /** Yemlikteki tavukların id listesi (arayüz için). */
    public List<Integer> eatingSnapshot() {
        lock.lock();
        try {
            List<Integer> ids = new ArrayList<>();
            for (Chicken ch : eating) ids.add(ch.getChickenId());
            return ids;
        } finally {
            lock.unlock();
        }
    }

    /** EDF kuyruğu sırasıyla "id(deadline)" metinleri (arayüz için). */
    public List<String> queueSnapshot() {
        lock.lock();
        try {
            List<Chicken> copy = new ArrayList<>(readyQueue);
            Collections.sort(copy, EDF_ORDER);
            List<String> out = new ArrayList<>();
            for (Chicken ch : copy) out.add(ch.getChickenId() + " (dl " + ch.absDeadline + ")");
            return out;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Tüm tavukların verilen andaki görüntüsü.
     * @param time kesirli simülasyon zamanı; işlenmiş son saniye ile bir sonraki saniye arasına sıkıştırılır.
     */
    public ChickenView[] snapshot(double time) {
        lock.lock();
        try {
            double now = Math.max(processedUntil, Math.min(time, processedUntil + 0.999));
            ChickenView[] views = new ChickenView[chickens.size()];
            for (int i = 0; i < chickens.size(); i++) {
                views[i] = viewOf(chickens.get(i), now);
            }
            return views;
        } finally {
            lock.unlock();
        }
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    /**
     * Doygunluk ölçeği (grafik ve çubuklar):
     *  YİYOR : +100 * (yenen süre / C)           -> 0'dan +100'e çıkar
     *  TOK   : +100 * (kalan tokluk / T)         -> +100'den 0'a iner (kovulan tavuk daha aşağıdan başlar)
     *  ACIKTI: -100 * (aç geçen süre / S)        -> 0'dan -100'e iner
     *  ÖLÜ   : -100
     */
    private ChickenView viewOf(Chicken ch, double now) {
        double eatProg = 0, fullRem = 0, dlRem = 0, satiety, secondsLeft = 0;
        switch (ch.state) {
            case EATING:
                eatProg = clamp01((now - ch.seatedAt) / ch.getC());
                dlRem = clamp01((ch.absDeadline - ch.seatedAt) / (double) ch.getS()); // oturduğu anda donar
                satiety = 100.0 * eatProg;
                secondsLeft = ch.finishAt - now;
                break;
            case FULL:
                eatProg = ch.lastMealFraction;
                fullRem = clamp01((ch.fullUntil - now) / ch.getT());
                dlRem = 1.0;
                satiety = 100.0 * fullRem;
                secondsLeft = ch.fullUntil - now;
                break;
            case HUNGRY:
                dlRem = clamp01((ch.absDeadline - now) / ch.getS());
                satiety = -100.0 * clamp01((now - ch.hungrySince) / ch.getS());
                secondsLeft = ch.absDeadline - now;
                break;
            case DEAD:
            default:
                satiety = -100.0;
                break;
        }
        return new ChickenView(ch.getChickenId(), ch.getC(), ch.getT(), ch.getS(), ch.state,
                eatProg, fullRem, dlRem, satiety, Math.max(0, secondsLeft), ch.absDeadline,
                ch.completedMeals, ch.preemptedCount, ch.deathTime);
    }

    /** Simülasyon sonu özet satırları (konsol ve rapor için). */
    public List<String> summary() {
        lock.lock();
        try {
            List<String> lines = new ArrayList<>();
            for (Chicken ch : chickens) {
                String status = ch.state == ChickenState.DEAD ? "ÖLDÜ (t=" + ch.deathTime + ")" : "Hayatta";
                String slack = ch.minSlack == Integer.MAX_VALUE ? "-" : ch.minSlack + " sn";
                lines.add(String.format("%-8s C=%-2d T=%-2d S=%-2d | %-14s | tam öğün: %d | kovulma: %d | en dar kurtuluş: %s",
                        ch, ch.getC(), ch.getT(), ch.getS(), status, ch.completedMeals, ch.preemptedCount, slack));
            }
            return lines;
        } finally {
            lock.unlock();
        }
    }
}
