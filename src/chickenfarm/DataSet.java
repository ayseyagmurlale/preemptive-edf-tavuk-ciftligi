package chickenfarm;

/**
 * Ödevde verilen test veri setleri.
 * Her satır: {C (tam doyma süresi), T (tam tok kalma süresi), S (açlık dayanma / ölüm eşiği)} saniye cinsinden.
 */
public enum DataSet {

    ORIGINAL("Orijinal veri seti", new int[][]{
            {15, 20, 25}, // Tavuk 0
            {4, 15, 6},   // Tavuk 1
            {12, 25, 22}, // Tavuk 2
            {5, 12, 7},   // Tavuk 3
            {15, 30, 28}, // Tavuk 4
            {6, 18, 8},   // Tavuk 5
            {10, 22, 15}, // Tavuk 6
            {3, 10, 4},   // Tavuk 7
            {14, 28, 24}, // Tavuk 8
            {7, 19, 10}   // Tavuk 9
    }),

    /** Ödevin 6. maddesindeki soru: Tavuk0 S=10, Tavuk2 S=11, Tavuk8 S=12. */
    MODIFIED("Değiştirilmiş veri seti (S0=10, S2=11, S8=12)", new int[][]{
            {15, 20, 10}, // Tavuk 0  (S: 25 -> 10)
            {4, 15, 6},
            {12, 25, 11}, // Tavuk 2  (S: 22 -> 11)
            {5, 12, 7},
            {15, 30, 28},
            {6, 18, 8},
            {10, 22, 15},
            {3, 10, 4},
            {14, 28, 12}, // Tavuk 8  (S: 24 -> 12)
            {7, 19, 10}
    }),

    /** Hocanın labda verdiği zorlu veri seti (demoda kullanıldı). */
    HOCA("Zorlu veri seti (lab)", new int[][]{
            {14, 5, 6},  // Tavuk 0
            {6, 5, 4},   // Tavuk 1
            {12, 6, 7},  // Tavuk 2
            {5, 5, 3},   // Tavuk 3
            {15, 4, 6},  // Tavuk 4
            {7, 6, 4},   // Tavuk 5
            {10, 4, 3},  // Tavuk 6
            {4, 4, 3},   // Tavuk 7
            {12, 5, 5},  // Tavuk 8
            {7, 5, 4}    // Tavuk 9
    });

    private final String title;
    private final int[][] params;

    DataSet(String title, int[][] params) {
        this.title = title;
        this.params = params;
    }

    public String getTitle() {
        return title;
    }

    public int size() {
        return params.length;
    }

    public int c(int i) {
        return params[i][0];
    }

    public int t(int i) {
        return params[i][1];
    }

    public int s(int i) {
        return params[i][2];
    }

    @Override
    public String toString() {
        return title;
    }
}
