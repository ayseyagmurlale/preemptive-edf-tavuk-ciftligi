package chickenfarm.gui;

import chickenfarm.ChickenState;
import chickenfarm.ChickenView;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridLayout;

/**
 * Tek bir tavuğun canlı izleme paneli.
 * Arka plan rengi + metin durumu gösterir; 3 ilerleme çubuğu:
 *  1) Yeme ilerlemesi (C'ye göre), 2) Kalan tokluk (T'ye göre), 3) Ölüm eşiği geri sayımı (S'ye göre).
 */
public class ChickenPanel extends JPanel {

    private final JLabel titleLabel = new JLabel();
    private final JLabel stateLabel = new JLabel();
    private final JLabel infoLabel = new JLabel();
    private final JProgressBar eatBar = createBar(new Color(40, 140, 40));
    private final JProgressBar fullBar = createBar(new Color(40, 90, 200));
    private final JProgressBar deadlineBar = createBar(new Color(210, 50, 40));

    public ChickenPanel(int id, int c, int t, int s) {
        setLayout(new GridLayout(6, 1, 2, 2));
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Color.DARK_GRAY, 1),
                BorderFactory.createEmptyBorder(4, 6, 4, 6)));
        titleLabel.setText("Tavuk " + id + "   (C=" + c + ", T=" + t + ", S=" + s + ")");
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 13f));
        stateLabel.setFont(stateLabel.getFont().deriveFont(Font.BOLD, 16f));
        infoLabel.setFont(infoLabel.getFont().deriveFont(11f));
        add(titleLabel);
        add(stateLabel);
        add(eatBar);
        add(fullBar);
        add(deadlineBar);
        add(infoLabel);
        showView(null);
    }

    private static JProgressBar createBar(Color fg) {
        JProgressBar bar = new JProgressBar(0, 1000);
        bar.setStringPainted(true);
        bar.setForeground(fg);
        return bar;
    }

    /** Arayüz thread'inden (EDT) çağrılır. */
    public void showView(ChickenView v) {
        if (v == null) {
            setBackground(ChickenState.HUNGRY.getColor());
            stateLabel.setText("Bekleniyor...");
            setBar(eatBar, "Yeme", 0);
            setBar(fullBar, "Tokluk", 0);
            setBar(deadlineBar, "Ölüm eşiği", 1);
            infoLabel.setText(" ");
            return;
        }
        setBackground(v.state.getColor());
        String extra;
        switch (v.state) {
            case EATING:
                extra = String.format("doymasına %.1f sn", v.secondsLeft);
                break;
            case FULL:
                extra = String.format("acıkmasına %.1f sn", v.secondsLeft);
                break;
            case HUNGRY:
                extra = String.format("ölümüne %.1f sn (dl=%d)", v.secondsLeft, v.absDeadline);
                break;
            default:
                extra = "t=" + v.deathTime + " sn'de öldü";
        }
        stateLabel.setText(v.state.getLabel() + "  —  " + extra);
        setBar(eatBar, "Yeme", v.eatProgress);
        setBar(fullBar, "Tokluk", v.fullRemaining);
        setBar(deadlineBar, "Ölüm eşiği", v.deadlineRemaining);
        infoLabel.setText(String.format("Doygunluk %+.0f%%  |  Öğün %d  |  Kovulma %d",
                v.satiety, v.completedMeals, v.preemptedCount));
    }

    private static void setBar(JProgressBar bar, String name, double fraction) {
        int val = (int) Math.round(fraction * 1000);
        bar.setValue(val);
        bar.setString(String.format("%s: %%%d", name, Math.round(fraction * 100)));
    }
}
