package chickenfarm.gui;

import javax.imageio.ImageIO;
import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * 90 saniyelik Zaman / Doygunluk çizgi grafiği (harici kütüphane kullanmadan Java2D ile).
 * Yatay eksen: zaman (0-90 sn). Dikey eksen: -%100 (açlıktan ölüm) .. +%100 (tam tok).
 * 10 tavuk için 10 farklı renk.
 */
public class SatietyChartPanel extends JPanel {

    public static final Color[] LINE_COLORS = {
            new Color(31, 119, 180), new Color(255, 127, 14), new Color(44, 160, 44),
            new Color(214, 39, 40), new Color(148, 103, 189), new Color(140, 86, 75),
            new Color(227, 119, 194), new Color(80, 80, 80), new Color(188, 189, 34),
            new Color(23, 190, 207)
    };

    private final double[][] data;
    private final int duration;
    private final String title;

    public SatietyChartPanel(double[][] data, int duration, String title) {
        this.data = data;
        this.duration = duration;
        this.title = title;
        setBackground(Color.WHITE);
        setPreferredSize(new Dimension(1200, 650));
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        draw((Graphics2D) g, getWidth(), getHeight());
    }

    private void draw(Graphics2D g, int w, int h) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);

        int left = 70, right = 150, top = 50, bottom = 55;
        int pw = w - left - right, ph = h - top - bottom;

        // Başlık
        g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif", Font.BOLD, 16));
        g.drawString(title, left, 30);

        // Izgara ve eksen etiketleri
        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        FontMetrics fm = g.getFontMetrics();
        for (int p = -100; p <= 100; p += 25) {
            int y = yOf(p, top, ph);
            g.setColor(p == 0 ? new Color(120, 120, 120) : new Color(225, 225, 225));
            g.drawLine(left, y, left + pw, y);
            g.setColor(Color.DARK_GRAY);
            String lbl = (p > 0 ? "+" : "") + p + "%";
            g.drawString(lbl, left - 8 - fm.stringWidth(lbl), y + 4);
        }
        for (int s = 0; s <= duration; s += 10) {
            int x = xOf(s, left, pw);
            g.setColor(new Color(235, 235, 235));
            g.drawLine(x, top, x, top + ph);
            g.setColor(Color.DARK_GRAY);
            String lbl = String.valueOf(s);
            g.drawString(lbl, x - fm.stringWidth(lbl) / 2, top + ph + 18);
        }
        g.setColor(Color.BLACK);
        g.drawRect(left, top, pw, ph);
        g.drawString("Zaman (sn)", left + pw / 2 - 30, top + ph + 40);

        // Dikey eksen başlığı (döndürülmüş)
        Graphics2D gr = (Graphics2D) g.create();
        gr.rotate(-Math.PI / 2);
        gr.drawString("Doygunluk (%)  [-100 = açlıktan ölüm, +100 = tam tok]", -(top + ph / 2 + 160), 18);
        gr.dispose();

        // Çizgiler
        Stroke old = g.getStroke();
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < data.length; i++) {
            Path2D path = new Path2D.Double();
            for (int s = 0; s <= duration; s++) {
                double x = xOf(s, left, pw), y = yOf(data[i][s], top, ph);
                if (s == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            g.setColor(LINE_COLORS[i % LINE_COLORS.length]);
            g.draw(path);
        }
        g.setStroke(old);

        // Lejant
        int lx = left + pw + 20, ly = top + 10;
        for (int i = 0; i < data.length; i++) {
            g.setColor(LINE_COLORS[i % LINE_COLORS.length]);
            g.fillRect(lx, ly + i * 22, 22, 6);
            g.setColor(Color.BLACK);
            g.drawString("Tavuk " + i, lx + 30, ly + i * 22 + 8);
        }
    }

    private int xOf(double sec, int left, int pw) {
        return left + (int) Math.round(sec / duration * pw);
    }

    private int yOf(double pct, int top, int ph) {
        return top + (int) Math.round((100 - pct) / 200.0 * ph);
    }

    /** Grafiği PNG dosyasına kaydeder (rapordaki ekran görüntüsü için). */
    public void saveAsPng(File file, int w, int h) throws IOException {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        draw(g, w, h);
        g.dispose();
        ImageIO.write(img, "png", file);
    }
}
