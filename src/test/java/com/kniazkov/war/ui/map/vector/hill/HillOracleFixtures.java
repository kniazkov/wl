package com.kniazkov.war.ui.map.vector.hill;

import java.util.List;

/**
 * SHA-256 независимого числового эталона из pinned hills.html (a0bdbe2).
 * Генератор src/test/oracles/hill-field.js; на входе SHA-256
 * c76fffd63e411d1989d8e1b6ac98a4fef90a4b6e47c741f4e5c2669b680654f7.
 * Каждое число округлено до 10^-8 и записано восьмибайтным little-endian целым.
 */
final class HillOracleFixtures {
    private HillOracleFixtures() {
    }

    static List<Case> cases() {
        return List.of(ridge(), separate(), valley(), single(), flat(), edge(), broad());
    }

    private static Case ridge() {
        return new Case("pinned-0", List.of(
                ".........#######",
                ".......#########",
                "......##########",
                "......##########",
                ".......#########",
                ".....###########",
                "...###########..",
                "..###########...",
                ".....#######....",
                "........###....."),
                24252, "e119a5156de7b6e4a3ffd30ba7e8a1116600e6d0aa39ebebe3397ed22782eab0",
                248, "8f456ed629da68edef3bcb054855ca9d9bece1ed605dd05fa1abad38748099df", 1290, 21);
    }

    private static Case separate() {
        return new Case("pinned-1", List.of(
                "................",
                "..........####..",
                "...#....#######.",
                ".......########.",
                "......####..##..",
                "....####........",
                "..####.....#....",
                ".###......###...",
                "...........##...",
                "................"),
                24252, "2412d543310278ff5a45990f781b2cb924b0a2b3cb52ac846b04b8e08a5374e6",
                86, "3eb6422e876664af157da6d8d2e22247c2dac5631ae130649c64bada3d15c85b", 602, 15);
    }

    private static Case valley() {
        return new Case("pinned-2", List.of(
                "####........####",
                "#####......#####",
                "#######.....####",
                "########....####",
                "#########....###",
                "#########.....##",
                "######......####",
                "###.......######",
                "##....##########",
                "....############"),
                24252, "a99e45868328e1a68241d9c87925492c092ffdf873fa2d9e9b9e0b12620d1d87",
                394, "3895264999c1d98534fd2ae5e1cb77ab8e9042ed59394247abf26afa7c0c1acb", 1562, 20);
    }

    private static Case single() {
        return new Case("single", List.of(
                ".....",
                ".....",
                "..#..",
                ".....",
                "....."),
                4026, "47d66942527b9e0ce403734933e5a281a84427020f0252dfbfd070eccfca1c21",
                2, "430a07b86c865a540a6e4404c0197881e0d652ead4b50b372912fad12aeef12f", 18, 2);
    }

    private static Case flat() {
        return new Case("flat", List.of(
                ".......",
                ".......",
                ".......",
                ".......",
                ".......",
                "......."),
                6636, "7340fcca93933e0a1c0c4b58ac93d5e113709ea01ba2f7d3c0a04238be599a68",
                0, "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", 0, 0);
    }

    private static Case edge() {
        return new Case("edge", List.of(
                "##......",
                "#.......",
                ".......#",
                ".......#",
                ".....###",
                ".....###"),
                7584, "f1be2b4090b9137caf0e17298aa35b4fc693b0da138949f380c91b8590c57242",
                82, "527da153be50b9429f7904b56438e9caa79aa68d89de0598b29b1c137490b8d3", 149, 15);
    }

    private static Case broad() {
        return new Case("broad", java.util.Collections.nCopies(24, "#".repeat(32)),
                113088, "9fc250c3d6a4e2b13897576bc22429dbe65f91528f524f97e03b418dc89a46f8",
                2016, "3cc020a5fbfc0142201f8adb29fa4d8bfabee3ef1935a66170e26480cff5fdf3", 11357, 19);
    }

    record Case(String name, List<String> rows, int heights, String heightDigest, int bumps, String parameterDigest,
                int references, int maxBucket) {
        HillField field() {
            return new HillField(new HillMask(rows.getFirst().length(), rows.size(),
                    (x, y) -> rows.get(y).charAt(x) == '#'));
        }
    }
}
