package chickenfarm;

import java.util.Comparator;

/**
 * EDF (Earliest Deadline First) sıralama kuralı.
 *
 * Ders notu (Hafta 12): EDF'de çalışmaya hazır görevler arasından MUTLAK deadline'ı
 * en yakın olana kaynak verilir. Mutlak deadline her tetiklenmede yeniden hesaplanır:
 *     d = t_release + D      (bizde: absDeadline = acıktığı an + S)
 * Bu yüzden öncelikler sabit değil, çalışma anında dinamik olarak değişir.
 *
 * Bu sınıf hem bekleme kuyruğunu (PriorityQueue) sıralamak hem de yemlikteki
 * "en rahat" tavuğu (deadline'ı en uzak olan) bulmak için kullanılır.
 */
public class EdfComparator implements Comparator<Chicken> {

    @Override
    public int compare(Chicken a, Chicken b) {
        // Kabul kontrolü açıksa: garanti listesindeki (admitted) tavuklar her zaman önce gelir.
        // Kapalıyken herkes admitted=true olduğundan bu satır sıralamayı değiştirmez (saf EDF).
        if (a.admitted != b.admitted) {
            return a.admitted ? -1 : 1;
        }
        // Önce mutlak deadline: küçük olan (daha acil) önce gelir
        if (a.absDeadline != b.absDeadline) {
            return Integer.compare(a.absDeadline, b.absDeadline);
        }
        // Eşitlikte küçük id önce gelir (her çalıştırmada aynı sonuç için)
        return Integer.compare(a.getChickenId(), b.getChickenId());
    }
}
