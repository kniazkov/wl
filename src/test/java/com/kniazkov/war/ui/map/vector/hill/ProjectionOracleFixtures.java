package com.kniazkov.war.ui.map.vector.hill;

import java.util.List;
import java.util.Map;

/** Независимые числовые эталоны original/adapted slopes, src/test/oracles/hill-projection.js. */
final class ProjectionOracleFixtures {
    private ProjectionOracleFixtures() {
    }

    static List<Case> cases() {
        return List.of(
                new Case("pinned-0", 212065, "953ba83dac44eefed2881ec5fee2c10b777d3511cc742944555af07ab8cb4b03",
                        "1a1957f636856726dc4537b5d1364475b246f3aafe1509eccbebe2d46d5407b1", 3697),
                new Case("pinned-1", 212065, "0d8b0bed3a19bfaf414c35ab66dd0b9a8b6fc26ae29ca53c49d40ba90a0c7d3a",
                        "610db5e60b6a4aa8c2c6b74f86d2eeabf5b830372c677768188b6e96e5bf68d7", 1581),
                new Case("pinned-2", 212065, "2e8f4e56c33c2ff03d5a3d4ca9f08548768b1c2100bf40b2306de8d4e114f5a7",
                        "17a15a810ed0fcbcd455121ed71ccaad34154d9e1fa6c30fd51509019bfac5a1", 4519),
                new Case("single", 34225, "b0ad3b67ea023c1550ba736043e5e34c85b4cba5b11ea0f0d81236e5f6b3cecf",
                        "24458024eb2bcb86a6a9edefbff5e728f32a1e4cd1a79fa7eb42007c97d3491b", 32),
                new Case("flat", 56797, "a0ab9cce4d0258c3756be85f88724a2dcc0c3d108fcd0e58a2eecd7562ca1e40",
                        "6525a4baceb400aaea11352da584faf8d66af9f8f9a30454f89550f0aa7a48ee", 0),
                new Case("edge", 64753, "50f68cf5585143bd115e2f622bde0ab159154895b1122a17acc9f59ca6a094df",
                        "5c72a68c9f52b90a3c0e9fc12eb25a51a4381a7ae34abc89ab294cbcfca6d825", 440));
    }

    static Map<Integer, Double> guards(String name) {
        return switch (name) {
            case "pinned-0" -> guards0();
            case "pinned-1" -> guards1();
            case "pinned-2" -> guards2();
            case "edge" -> guards5();
            default -> Map.of();
        };
    }

    private static Map<Integer, Double> guards0() {
        return Map.ofEntries(
                Map.entry(4468, 6.687061915000919),
                Map.entry(43389, 72.74636108499995),
                Map.entry(44071, 75.13619015499926),
                Map.entry(46372, 86.76193095500027),
                Map.entry(58925, 101.00457663499968),
                Map.entry(63127, 106.308468535001),
                Map.entry(67254, 116.03774925499987),
                Map.entry(74815, 132.7019426750002),
                Map.entry(79941, 135.11628895499933),
                Map.entry(91590, 161.19931678499958),
                Map.entry(104364, 179.34608166499964),
                Map.entry(107394, 188.9553432950004),
                Map.entry(110204, 187.93402432499926),
                Map.entry(113094, 192.64113445500047),
                Map.entry(114283, 194.21888331499935),
                Map.entry(128774, 221.14603350500047),
                Map.entry(146561, 251.66829352500045),
                Map.entry(148613, 255.5024412749995),
                Map.entry(150746, 262.4396392850006),
                Map.entry(170672, 291.9074683950004),
                Map.entry(202544, 357.51956895499984));
    }

    private static Map<Integer, Double> guards1() {
        return Map.ofEntries(
                Map.entry(54157, 99.48144413500094),
                Map.entry(75864, 128.0296775450001),
                Map.entry(83495, 141.8452004950009),
                Map.entry(85705, 145.42193020500036),
                Map.entry(95724, 163.99058727500082),
                Map.entry(96800, 169.66010657500095),
                Map.entry(96877, 164.07637026500066),
                Map.entry(97245, 165.2669066350002),
                Map.entry(97920, 167.66351431499928),
                Map.entry(103900, 177.16915703500024),
                Map.entry(122732, 209.32550143500086),
                Map.entry(124018, 212.50316653500093),
                Map.entry(137206, 240.54503312499986),
                Map.entry(146561, 251.66829352500045));
    }

    private static Map<Integer, Double> guards2() {
        return Map.ofEntries(
                Map.entry(9914, 15.585140364999287),
                Map.entry(11515, 17.15226174500098),
                Map.entry(28654, 47.821927714999774),
                Map.entry(32098, 53.05912781500092),
                Map.entry(32620, 54.79236946500052),
                Map.entry(46932, 86.27289029499903),
                Map.entry(51775, 87.76668094500052),
                Map.entry(62287, 112.22779129499962),
                Map.entry(65176, 113.4487898549998),
                Map.entry(68778, 121.2919559350008),
                Map.entry(71687, 126.6985566750001),
                Map.entry(76694, 142.13695088500057),
                Map.entry(80731, 139.48251926499944),
                Map.entry(103460, 176.41929893500026),
                Map.entry(112235, 200.32742468500084),
                Map.entry(119702, 209.91586874500055),
                Map.entry(124018, 212.50316653500093),
                Map.entry(149313, 254.23209421500042),
                Map.entry(150940, 257.28727931500083),
                Map.entry(181272, 313.72554702500094),
                Map.entry(192832, 330.4000285750004),
                Map.entry(200333, 350.48245534499955),
                Map.entry(202415, 348.45601467499944),
                Map.entry(208254, 363.56713095499975));
    }

    private static Map<Integer, Double> guards5() {
        return Map.ofEntries(
                Map.entry(1237, 2.9456779749998425),
                Map.entry(9713, 32.809020515000476),
                Map.entry(54746, 185.6207121750009),
                Map.entry(54987, 185.8825624350004));
    }

    record Case(String name, int size, String shadeDigest, String sourceDigest, int gaps) {
        HillField field() {
            return HillOracleFixtures.cases().stream().filter(fixture -> fixture.name().equals(name))
                    .findFirst().orElseThrow().field();
        }
    }
}
