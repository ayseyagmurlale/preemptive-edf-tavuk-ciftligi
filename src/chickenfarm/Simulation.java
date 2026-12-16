package chickenfarm;

import java.util.ArrayList;
import java.util.List;

/**
 * Simülasyonu kurar ve yönetir.
 * - 10 tavuk thread'ini oluşturup başlatır.
 * - Ayrı bir "saat" thread'i her simülasyon saniyesinde monitörü ilerletir ve
 *   doygunluk değerlerini kaydeder (zaman/doygunluk grafiği için).
 * - 90 saniye dolunca monitörü kapatır, thread'leri sonlandırır.
 */
public class Simulation {

    public static final int DURATION = 90; // 1.5 dakika

    private final DataSet dataSet;
    private final SimClock clock;
    private final FeederMonitor feeder;
    private final SatietyRecorder recorder;
    private final List<Chicken> chickens = new ArrayList<>();
    private Thread clockThread;
    private volatile Runnable onFinished;
    private boolean admissionControl = false;
    private int portionTarget = 0;

    public Simulation(DataSet dataSet, double speed) throws ChickenParameterException {
        this.dataSet = dataSet;
        this.clock = new SimClock(speed);
        this.feeder = new FeederMonitor(clock, DURATION);
        this.recorder = new SatietyRecorder(dataSet.size(), DURATION);
        for (int i = 0; i < dataSet.size(); i++) {
            Chicken ch = new Chicken(i, dataSet.c(i), dataSet.t(i), dataSet.s(i), feeder);
            feeder.addChicken(ch);
            chickens.add(ch);
        }
    }

    /** Kabul kontrolünü açar/kapatır. start()'tan önce çağrılmalı. Kapalıyken saf EDF çalışır. */
    public void setAdmissionControl(boolean on) {
        this.admissionControl = on;
    }

    /**
     * Dengeli beslemeyi açar: tavuk tam doymak yerine yaklaşık 'seconds' saniye tok kalacak kadar yer
     * ve yerini bırakır. 0 = kapalı. start()'tan önce çağrılmalı.
     */
    public void setPortionTarget(int seconds) {
        this.portionTarget = seconds;
    }

    public void setOnFinished(Runnable r) {
        this.onFinished = r;
    }

    public void start() {
        if (admissionControl) {
            feeder.applyAdmissionControl();
        }
        feeder.setPortionTarget(portionTarget);
        clock.start();
        for (Chicken ch : chickens) {
            ch.start();
        }
        clockThread = new ClockThread();
        clockThread.setDaemon(true);
        clockThread.start();
    }

    /**
     * Saat thread'i: her saniye başında monitörü ilerletir ve doygunluk kaydı alır.
     * Hafta 1-2 / 12: periyodik (time-triggered) görev — "her 1 sn'de bir çalıştır".
     */
    private class ClockThread extends Thread {
        ClockThread() {
            super("Saat");
        }

        @Override
        public void run() {
            clockLoop();
        }
    }

    private void clockLoop() {
        try {
            for (int sec = 0; sec <= DURATION; sec++) {
                long nanos = clock.nanosUntil(sec);
                if (nanos > 0) {
                    Thread.sleep(nanos / 1_000_000L, (int) (nanos % 1_000_000L));
                }
                feeder.tick(sec);
                recorder.record(sec, feeder.snapshot(sec));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            feeder.finish();
            for (Chicken ch : chickens) {
                try {
                    ch.join(2000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            Runnable r = onFinished;
            if (r != null) {
                r.run();
            }
        }
    }

    /** Pencere kapatılırsa simülasyonu durdurur (Hafta 6-7: interrupt ile kesinti). */
    public void stop() {
        if (clockThread != null) {
            clockThread.interrupt();
        }
    }

    public void join() throws InterruptedException {
        clockThread.join();
    }

    public DataSet getDataSet() {
        return dataSet;
    }

    public SimClock getClock() {
        return clock;
    }

    public FeederMonitor getFeeder() {
        return feeder;
    }

    public SatietyRecorder getRecorder() {
        return recorder;
    }
}
