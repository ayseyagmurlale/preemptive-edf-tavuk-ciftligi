package chickenfarm;

/**
 * Geçersiz tavuk parametresi için özel (checked) istisna.
 *
 * Ders notu (Hafta 5): Java'da istisnalar Exception sınıfından türetilen nesnelerdir
 * ve hata hakkında bilgi taşıyabilir (IntegerConstraintError örneğindeki gibi).
 * C, T ve S süreleri pozitif olmalıdır; aksi halde tavuk nesnesi oluşturulmaz
 * ve hata, çağıran tarafa (Simulation -> arayüz) iletilir.
 */
public class ChickenParameterException extends Exception {

    private final int chickenId;
    private final String parameterName;
    private final int value;

    public ChickenParameterException(int chickenId, String parameterName, int value) {
        super();
        this.chickenId = chickenId;
        this.parameterName = parameterName;
        this.value = value;
    }

    @Override
    public String getMessage() {
        return "Tavuk " + chickenId + " için geçersiz parametre: " + parameterName + " = " + value
                + " (pozitif bir tam sayı olmalı)";
    }
}
