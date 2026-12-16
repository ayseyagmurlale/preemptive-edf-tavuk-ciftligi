package chickenfarm;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;

/**
 * Arka planda her saniye her tavuğun doygunluk yüzdesini (-100..+100) kaydeder.
 * Simülasyon bitince grafik bu verilerden çizilir.
 * Yalnızca saat thread'i yazar; grafik ise simülasyon bittikten sonra okur.
 */
public class SatietyRecorder {

    private final double[][] data; // [tavuk][saniye]
    private final ChickenState[][] states;
    private final int duration;
    private volatile int lastRecorded = -1;

    public SatietyRecorder(int chickenCount, int durationSeconds) {
        this.duration = durationSeconds;
        this.data = new double[chickenCount][durationSeconds + 1];
        this.states = new ChickenState[chickenCount][durationSeconds + 1];
    }

    public void record(int second, ChickenView[] views) {
        for (ChickenView v : views) {
            data[v.id][second] = v.satiety;
            states[v.id][second] = v.state;
        }
        lastRecorded = second;
    }

    public double[][] getData() {
        return data;
    }

    public int getDuration() {
        return duration;
    }

    public int getLastRecorded() {
        return lastRecorded;
    }

    /** Verileri CSV olarak kaydeder (rapordaki yorumlar için faydalı). */
    public void writeCsv(File file) throws IOException {
        PrintWriter pw = new PrintWriter(new OutputStreamWriter(new FileOutputStream(file), "UTF-8"));
        try {
            StringBuilder header = new StringBuilder("saniye");
            for (int i = 0; i < data.length; i++) header.append(";tavuk").append(i);
            pw.println(header);
            for (int sec = 0; sec <= lastRecorded; sec++) {
                StringBuilder row = new StringBuilder(String.valueOf(sec));
                for (int i = 0; i < data.length; i++) {
                    row.append(';').append(Math.round(data[i][sec])).append(' ')
                            .append(states[i][sec] == null ? "" : states[i][sec].getLabel());
                }
                pw.println(row);
            }
        } finally {
            pw.close(); // Hafta 5: finally bloğu her durumda çalışır, dosya mutlaka kapanır
        }
    }
}
