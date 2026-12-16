package chickenfarm;

/**
 * Simülasyon saati.
 * Simülasyon zamanı tam saniyelerle ilerler (1 sn hassasiyet). Gerçek zamana çevirme
 * {@code speed} katsayısı ile yapılır: speed = 1 ise 1 simülasyon saniyesi = 1 gerçek saniye.
 * (Hızlı test için speed büyütülebilir; çizelgeleme kararları bundan etkilenmez.)
 */
public class SimClock {

    private final double speed;
    private volatile long startNanos;

    public SimClock(double speed) {
        if (speed <= 0) {
            throw new IllegalArgumentException("speed > 0 olmalı");
        }
        this.speed = speed;
    }

    /** Saati başlatır; t = 0 anı budur. */
    public void start() {
        startNanos = System.nanoTime();
    }

    /** Bir simülasyon saniyesinin gerçek süresi (nanosaniye). */
    public long nanosPerSecond() {
        return (long) (1_000_000_000L / speed);
    }

    /** Başlangıçtan beri geçen simülasyon zamanı (kesirli saniye; arayüzdeki akıcı çubuklar için). */
    public double nowExact() {
        return (System.nanoTime() - startNanos) / (double) nanosPerSecond();
    }

    /** İçinde bulunulan tam simülasyon saniyesi. */
    public int currentSecond() {
        return (int) Math.floor(nowExact());
    }

    /** Verilen simülasyon saniyesine kadar kalan gerçek süre (ns). Geçmişse 0 döner. */
    public long nanosUntil(int simSecond) {
        long target = startNanos + simSecond * nanosPerSecond();
        return Math.max(0L, target - System.nanoTime());
    }
}
