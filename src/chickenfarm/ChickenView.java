package chickenfarm;

/**
 * Bir tavuğun belirli bir andaki değişmez (immutable) görüntüsü.
 * Arayüz ve kayıt (grafik) bu nesneleri okur; böylece tavukların canlı durumuna
 * kilit dışından dokunulmaz.
 */
public final class ChickenView {
    public final int id;
    public final int c, t, s;
    public final ChickenState state;
    /** Yeme ilerlemesi 0..1 (YİYOR iken anlık, TOK iken son öğünde yenen oran). */
    public final double eatProgress;
    /** Kalan tokluk 0..1 (T'ye oranla). */
    public final double fullRemaining;
    /** Ölüm eşiğine kalan süre 0..1 (S'ye oranla). */
    public final double deadlineRemaining;
    /** Grafik değeri: -100 (açlıktan ölüm) .. +100 (tam tok). */
    public final double satiety;
    /** Duruma göre kalan süre metni için saniye değeri. */
    public final double secondsLeft;
    public final int absDeadline;
    public final int completedMeals;
    public final int preemptedCount;
    public final int deathTime;

    ChickenView(int id, int c, int t, int s, ChickenState state, double eatProgress,
                double fullRemaining, double deadlineRemaining, double satiety, double secondsLeft,
                int absDeadline, int completedMeals, int preemptedCount, int deathTime) {
        this.id = id;
        this.c = c;
        this.t = t;
        this.s = s;
        this.state = state;
        this.eatProgress = eatProgress;
        this.fullRemaining = fullRemaining;
        this.deadlineRemaining = deadlineRemaining;
        this.satiety = satiety;
        this.secondsLeft = secondsLeft;
        this.absDeadline = absDeadline;
        this.completedMeals = completedMeals;
        this.preemptedCount = preemptedCount;
        this.deathTime = deathTime;
    }
}
