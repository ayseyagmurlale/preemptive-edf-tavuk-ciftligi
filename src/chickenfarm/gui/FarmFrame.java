package chickenfarm.gui;

import chickenfarm.ChickenParameterException;
import chickenfarm.ChickenView;
import chickenfarm.DataSet;
import chickenfarm.FeederMonitor;
import chickenfarm.SatietyRecorder;
import chickenfarm.Simulation;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.util.List;

/**
 * Ana pencere: gerçek zamanlı izleme arayüzü.
 * Üstte veri seti seçimi, zaman ve yemlik/kuyruk bilgisi; ortada 10 tavuk paneli;
 * altta olay günlüğü. Simülasyon 90 sn sonra bitince grafik penceresi açılır.
 */
public class FarmFrame extends JFrame {

    private final double speed;
    private final JComboBox<DataSet> dataSetBox = new JComboBox<>(DataSet.values());
    private final JCheckBox admissionBox = new JCheckBox("Kabul kontrolü");
    private final JCheckBox portionBox = new JCheckBox("Bütçe denetimi (dengeli besleme)");
    private final JButton startButton = new JButton("Simülasyonu Başlat");
    private final JLabel timeLabel = new JLabel("t = 0 / " + Simulation.DURATION + " sn");
    private final JLabel feederLabel = new JLabel("Yemlik: []");
    private final JLabel queueLabel = new JLabel("EDF kuyruğu: []");
    private final JPanel gridPanel = new JPanel(new GridLayout(2, 5, 6, 6));
    private final JTextArea logArea = new JTextArea();
    private ChickenPanel[] panels = new ChickenPanel[0];

    private Simulation simulation;
    private Timer refreshTimer;

    public FarmFrame(double speed) {
        super("Preemptive EDF Tavuk Çiftliği Simülasyonu");
        this.speed = speed;
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLayout(new BorderLayout(6, 6));

        // Üst bilgi çubuğu
        JPanel top = new JPanel(new GridLayout(2, 1));
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        controls.add(new JLabel("Veri seti:"));
        controls.add(dataSetBox);
        controls.add(admissionBox);
        controls.add(portionBox);
        controls.add(startButton);
        timeLabel.setFont(timeLabel.getFont().deriveFont(Font.BOLD, 16f));
        controls.add(timeLabel);
        JPanel status = new JPanel(new FlowLayout(FlowLayout.LEFT, 20, 0));
        feederLabel.setFont(feederLabel.getFont().deriveFont(Font.BOLD, 14f));
        status.add(feederLabel);
        status.add(queueLabel);
        top.add(controls);
        top.add(status);
        add(top, BorderLayout.NORTH);

        gridPanel.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        add(gridPanel, BorderLayout.CENTER);

        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane scroll = new JScrollPane(logArea);
        scroll.setPreferredSize(new Dimension(100, 170));
        scroll.setBorder(BorderFactory.createTitledBorder("Olay günlüğü"));
        add(scroll, BorderLayout.SOUTH);

        startButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                startSimulation();
            }
        });
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                if (simulation != null) simulation.stop();
                System.exit(0);
            }
        });

        buildPanels((DataSet) dataSetBox.getSelectedItem());
        setSize(1450, 800);
        setLocationRelativeTo(null);
    }

    private void buildPanels(DataSet ds) {
        gridPanel.removeAll();
        panels = new ChickenPanel[ds.size()];
        for (int i = 0; i < ds.size(); i++) {
            panels[i] = new ChickenPanel(i, ds.c(i), ds.t(i), ds.s(i));
            gridPanel.add(panels[i]);
        }
        gridPanel.revalidate();
        gridPanel.repaint();
    }

    private void startSimulation() {
        DataSet ds = (DataSet) dataSetBox.getSelectedItem();
        startButton.setEnabled(false);
        dataSetBox.setEnabled(false);
        admissionBox.setEnabled(false);
        portionBox.setEnabled(false);
        logArea.setText("");
        buildPanels(ds);

        try {
            simulation = new Simulation(ds, speed);
            simulation.setAdmissionControl(admissionBox.isSelected());
            // Dengeli besleme: her öğünde yaklaşık 1 sn tokluk kazanacak kadar ye, yerini bırak
            simulation.setPortionTarget(portionBox.isSelected() ? 1 : 0);
        } catch (ChickenParameterException ex) {
            // Hafta 5: hatalı veri seti arayüzde yakalanır, program çökmez
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Hatalı veri", JOptionPane.ERROR_MESSAGE);
            startButton.setEnabled(true);
            dataSetBox.setEnabled(true);
            admissionBox.setEnabled(true);
            portionBox.setEnabled(true);
            return;
        }
        // Monitör olaylarını günlüğe yaz
        simulation.getFeeder().addListener(new GuiLogger());
        // Simülasyon bitince grafik penceresini arayüz thread'inde aç
        simulation.setOnFinished(new Runnable() {
            @Override
            public void run() {
                SwingUtilities.invokeLater(new Runnable() {
                    @Override
                    public void run() {
                        onSimulationFinished();
                    }
                });
            }
        });

        // Arayüzü saniyede 10 kez yenile, çubuklar akıcı ilerler
        refreshTimer = new Timer(100, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                refresh();
            }
        });
        simulation.start();
        refreshTimer.start();
    }

    private void refresh() {
        if (simulation == null) return;
        FeederMonitor feeder = simulation.getFeeder();
        double now = Math.min(simulation.getClock().nowExact(), Simulation.DURATION);
        ChickenView[] views = feeder.snapshot(now);
        for (ChickenView v : views) {
            panels[v.id].showView(v);
        }
        timeLabel.setText(String.format("t = %d / %d sn", Math.max(0, feeder.getProcessedUntil()), Simulation.DURATION));
        feederLabel.setText("Yemlik (" + FeederMonitor.CAPACITY + " yer): " + feeder.eatingSnapshot());
        List<String> q = feeder.queueSnapshot();
        queueLabel.setText("EDF kuyruğu: " + q);
    }

    private void onSimulationFinished() {
        refresh();
        refreshTimer.stop();
        startButton.setEnabled(true);
        dataSetBox.setEnabled(true);
        admissionBox.setEnabled(true);
        portionBox.setEnabled(true);

        System.out.println("\n===== 90 SANİYE SONU ÖZET =====");
        for (String line : simulation.getFeeder().summary()) {
            System.out.println(line);
            logArea.append(line + "\n");
        }

        SatietyRecorder rec = simulation.getRecorder();
        boolean admission = admissionBox.isSelected();
        boolean portion = portionBox.isSelected();
        String title = "Zaman / Doygunluk Grafiği — " + simulation.getDataSet().getTitle()
                + (admission ? " + kabul kontrolü" : "") + (portion ? " + bütçe denetimi" : "");
        SatietyChartPanel chart = new SatietyChartPanel(rec.getData(), rec.getDuration(), title);

        // Rapor için PNG ve CSV olarak da kaydet
        String suffix = simulation.getDataSet().name().toLowerCase() + (admission ? "_kabul" : "") + (portion ? "_dengeli" : "");
        try {
            File dir = new File("cikti");
            dir.mkdirs();
            chart.saveAsPng(new File(dir, "grafik_" + suffix + ".png"), 1400, 750);
            rec.writeCsv(new File(dir, "doygunluk_" + suffix + ".csv"));
            logArea.append("Grafik ve CSV 'cikti' klasörüne kaydedildi.\n");
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Grafik kaydedilemedi: " + ex.getMessage());
        }

        JFrame chartFrame = new JFrame(title);
        chartFrame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        chartFrame.add(chart);
        chartFrame.pack();
        chartFrame.setLocationRelativeTo(this);
        chartFrame.setVisible(true);
    }

    /**
     * Monitör olaylarını hem konsola hem arayüzdeki günlüğe yazar.
     * Olay, monitör kilidi tutulurken tavuk/saat thread'inden gelir; Swing bileşenleri
     * yalnızca arayüz thread'inden (EDT) değiştirilmelidir, bu yüzden invokeLater kullanılır.
     */
    private class GuiLogger implements FeederMonitor.EventListener {
        @Override
        public void onEvent(int time, String message) {
            final String line = String.format("[t=%2d sn] %s%n", time, message);
            System.out.print(line);
            SwingUtilities.invokeLater(new Runnable() {
                @Override
                public void run() {
                    logArea.append(line);
                    logArea.setCaretPosition(logArea.getDocument().getLength());
                }
            });
        }
    }
}
