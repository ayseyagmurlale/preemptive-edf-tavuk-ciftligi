package chickenfarm;

import chickenfarm.gui.FarmFrame;
import chickenfarm.gui.SatietyChartPanel;

import javax.swing.SwingUtilities;
import java.io.File;

/**
 * Programın giriş noktası.
 *
 * Kullanım:
 *   java chickenfarm.Main                 : Swing arayüzü (gerçek zaman, 90 sn)
 *   java chickenfarm.Main --hiz 3         : arayüz 3 kat hızlı (deneme için)
 *   java chickenfarm.Main --konsol        : arayüzsüz çalışır, iki veri setini de koşar,
 *                                           grafikleri ve CSV'leri 'cikti' klasörüne kaydeder
 */
public class Main {

    public static void main(String[] args) throws Exception {
        double speed = 1.0;
        boolean console = false;
        for (int i = 0; i < args.length; i++) {
            if ("--konsol".equals(args[i])) {
                console = true;
            } else if ("--hiz".equals(args[i]) && i + 1 < args.length) {
                speed = Double.parseDouble(args[i + 1]);
                i++;
            }
        }

        if (console) {
            runConsole(speed == 1.0 ? 30.0 : speed);
        } else {
            // Swing arayüzü kendi thread'inde (Event Dispatch Thread) oluşturulmalıdır
            SwingUtilities.invokeLater(new GuiStarter(speed));
        }
    }

    /** Arayüzü EDT üzerinde açan Runnable (Hafta 6-7: Runnable arayüzü). */
    private static class GuiStarter implements Runnable {
        private final double speed;

        GuiStarter(double speed) {
            this.speed = speed;
        }

        @Override
        public void run() {
            new FarmFrame(speed).setVisible(true);
        }
    }

    /** Monitör olaylarını konsola yazan dinleyici. */
    private static class ConsoleLogger implements FeederMonitor.EventListener {
        @Override
        public void onEvent(int time, String message) {
            System.out.printf("[t=%2d sn] %s%n", time, message);
        }
    }

    /** Arayüzsüz mod: her iki veri setini çalıştırıp özet, grafik ve CSV üretir. */
    private static void runConsole(double speed) throws Exception {
        File dir = new File("cikti");
        dir.mkdirs();
        // {veri seti, kabul kontrolü (0/1), dengeli besleme hedefi (sn)}
        Object[][] runs = {
                {DataSet.ORIGINAL, 0, 0},
                {DataSet.MODIFIED, 0, 0},
                {DataSet.HOCA, 0, 0},
                {DataSet.HOCA, 1, 0},
                {DataSet.HOCA, 0, 1},
                {DataSet.MODIFIED, 0, 1}
        };
        for (Object[] r : runs) {
            DataSet ds = (DataSet) r[0];
            boolean admission = ((Integer) r[1]) == 1;
            int portion = (Integer) r[2];
            String extra = (admission ? " + kabul kontrolü" : "") + (portion > 0 ? " + bütçe denetimi" : "");
            System.out.println("\n################ " + ds.getTitle() + extra + " ################");
            Simulation sim = new Simulation(ds, speed);
            sim.setAdmissionControl(admission);
            sim.setPortionTarget(portion);
            sim.getFeeder().addListener(new ConsoleLogger());
            sim.start();
            sim.join(); // Hafta 6-7: join ile saat thread'inin bitmesini bekle
            System.out.println("\n===== 90 SANİYE SONU ÖZET =====");
            for (String line : sim.getFeeder().summary()) {
                System.out.println(line);
            }
            SatietyRecorder rec = sim.getRecorder();
            String suffix = ds.name().toLowerCase() + (admission ? "_kabul" : "") + (portion > 0 ? "_dengeli" : "");
            new SatietyChartPanel(rec.getData(), rec.getDuration(),
                    "Zaman / Doygunluk Grafiği — " + ds.getTitle() + extra)
                    .saveAsPng(new File(dir, "grafik_" + suffix + ".png"), 1400, 750);
            rec.writeCsv(new File(dir, "doygunluk_" + suffix + ".csv"));
        }
        System.out.println("\nGrafikler ve CSV dosyaları 'cikti' klasörüne kaydedildi.");
    }
}
