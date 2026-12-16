package chickenfarm;

import java.awt.Color;

/**
 * Bir tavuğun alabileceği durumlar.
 * Her durumun arayüzde gösterilecek Türkçe etiketi ve panel arka plan rengi vardır.
 */
public enum ChickenState {
    /** Yemlikte yem yiyor (CPU'da çalışan görev gibi). */
    EATING("YİYOR", new Color(120, 200, 120)),
    /** Tok; tokluk süresi bitene kadar yemliğe ihtiyacı yok. */
    FULL("TOK", new Color(130, 180, 235)),
    /** Acıktı; ölüm eşiği (deadline) geri sayımı devam ediyor, yemlik bekliyor. */
    HUNGRY("ACIKTI", new Color(250, 190, 90)),
    /** Deadline kaçırıldı, tavuk öldü. */
    DEAD("ÖLÜ", new Color(110, 110, 110));

    private final String label;
    private final Color color;

    ChickenState(String label, Color color) {
        this.label = label;
        this.color = color;
    }

    public String getLabel() {
        return label;
    }

    public Color getColor() {
        return color;
    }
}
