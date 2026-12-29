package com.kniazkov.war.ui.map.vector.water;

/** Пять чистых отсчётов второго цикла, без массива вычисляемого материала. */
record MicroDetailSamples(BankStratumGenerator.Sample distance, BankStratumGenerator.Sample bank,
                          BankStratumGenerator.Sample hill, BankStratumGenerator.Sample stone,
                          BankStratumGenerator.Sample wood) {
    static MicroDetailSamples of(ShoreDetailField field) {
        var base = field.shore().base();
        return new MicroDetailSamples(field.shore()::distance, field::bank,
                base::hill, base::stone, base::wood);
    }
}
