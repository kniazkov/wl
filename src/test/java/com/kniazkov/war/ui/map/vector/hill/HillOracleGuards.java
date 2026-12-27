package com.kniazkov.war.ui.map.vector.hill;

import java.util.Map;

/**
 * Независимые значения в пределах 10^-12 от границы округления хеша.
 * Проверяются с абсолютной погрешностью 10^-10 отдельно от квантования,
 * чтобы допустимая разница реализации sin/exp не меняла весь хеш.
 */
final class HillOracleGuards {
    private HillOracleGuards() {
    }

    static Map<Integer, Double> heights(String name) {
        return switch (name) {
            case "pinned-0" -> Map.ofEntries(
                    Map.entry(326, 5.5941705050003545),
                    Map.entry(898, 2.883528284999117),
                    Map.entry(4448, 12.297511694999354));
            case "pinned-2" -> Map.ofEntries(
                    Map.entry(13004, 12.320283265000873),
                    Map.entry(22909, 0.08073389500052643));
            case "broad" -> Map.ofEntries(
                    Map.entry(510, 5.5941705050003545),
                    Map.entry(1539, 0.3021454150004325),
                    Map.entry(1634, 2.883528284999117),
                    Map.entry(4935, 11.445222645000225),
                    Map.entry(6534, 0.3478679049994579),
                    Map.entry(11026, 1.5212494150002103),
                    Map.entry(28662, 10.20551495499932),
                    Map.entry(33842, 7.756769125000993),
                    Map.entry(40052, 5.070002004999333),
                    Map.entry(42284, 13.737851744999487),
                    Map.entry(45173, 0.08073389500052643),
                    Map.entry(53483, 1.341537415000089),
                    Map.entry(54039, 12.406991924999303),
                    Map.entry(54110, 6.065426515000409),
                    Map.entry(57731, 2.093503094999121),
                    Map.entry(63626, 1.7527050649995393),
                    Map.entry(67188, 10.100790595000257),
                    Map.entry(83237, 3.5632627750001884),
                    Map.entry(84988, 1.9754504249995435),
                    Map.entry(85385, 2.7119011849994026),
                    Map.entry(87545, 5.4169766949991525),
                    Map.entry(97128, 3.67342663500013),
                    Map.entry(97993, 13.483150285000628),
                    Map.entry(108333, 0.4375642950005338),
                    Map.entry(109271, 0.5221109049994138),
                    Map.entry(112114, 2.3222791450007447));
            default -> Map.of();
        };
    }

    static Map<Integer, Double> parameters(String name) {
        return switch (name) {
            case "broad" -> Map.ofEntries(
                    Map.entry(1655, 41.90653154499945),
                    Map.entry(5572, 0.9733227649994195),
                    Map.entry(10351, 28.102541614999062),
                    Map.entry(10394, 0.05415500499918137),
                    Map.entry(11056, 196.83362055500038),
                    Map.entry(12329, 714.8389368849993),
                    Map.entry(12614, 16.46869974499941));
            default -> Map.of();
        };
    }

}
