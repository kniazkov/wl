package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Terrain;
import java.util.List;

/** Контрольные SHA-256 всех двоичных Float32 полей исходного water.html. */
final class ShoreOracleFixtures {
    private static final List<Fixture> FIXTURES = List.of(
                new Fixture(new String[] {
                    "......hhhmmhh...", "..f...hhhhhh..ff", ".......hhhh..fff", ".....hhhmmhh.fff",
                    "....hhhmmmmfffff", "..~~hhhmmmm~~fff", "~~~~~hhmmm~~~~ff", "~~~~~~~mm~~~~~~~",
                    "~~~~~~~~~~~~~~~~", "~~~~~~~~~~~~~~~~"
                }, List.of(
                    "2a07901debfcaf6e369d2a33f1420902ef77d00c3601a13eea9434260da045b6",
                    "12ff88607488068520d73e3ba499b75becde2f607fd19c8c7c9429fa91dfe7ee",
                    "0de688453d1ff759d210b44fceb26df414ff34a811474227be62e38f427a46d0",
                    "30f7d034c4023a4ffd14dc7343187ae166fa2702a9549e9374832bd8ba5d0adc",
                    "a1f4f2136b4a29bd3c1f89b826e3a56e0927391893a155af339760fd22ee5392")),
                new Fixture(new String[] {
                    "..ff...........h", ".fff......hh..hh", "..ff...hhhmmmhhh", "hh...~~~~~hmmmhh",
                    "hhh.~~~~~~~hmmhh", "hh.~~~~~~~~~hhff", "hh..~~..~~~~~fff", "...ff...~~~~fff.",
                    "..ffff.hh..ffff.", "....f..hhh..ff.."
                }, List.of(
                    "95d62651f47270a5ca53b66a2387360e2604eaf872e8e62b55c4196fe4fa633b",
                    "e705fd7e030743f087781b7eae6ff0925ad715ba950f5de3981eaa37501e6e31",
                    "443167e95f88b2c645f8a492e81d6f3d636fcae2f75cc60819d9f760db13ebe0",
                    "be39b3cee4f2c1a1499c8b4cf09499e48db846a3b872fef45cfd32dc9c624abc",
                    "a2036c70b5162cbffc595b8531b6528a7008b93e02ae24ffc89a43b26829f83c")),
                new Fixture(new String[] {
                    "~~~~~~~~~~~~~~~~", "~~~~~ff~~~~~~~~~", "~~~.ffffhh~~~~~~", "~~..~ffhhmm~~~.~",
                    "~~...hhhmmm~~~~~", "~~~..hhmmhh~~~~~", "~~~~..hhhff.~~ff", "~f~~~...fff~~~ff",
                    "~~~~~~~..~~~~~~~", "~~~~~~~~~~~~~~~~"
                }, List.of(
                    "125a1150c9b48d48040efd9281c8a1559bdd587bce40fb990c985d71dff0d47c",
                    "7abd6792fa56c28b2b18e8b5acc280e82e6e6431535930a84b0d046af1bea700",
                    "8ce0132b017e45fb1367d8da31e23fec39087440dc598b01734b5062a06e2017",
                    "d494d3a673c49d485b86dbed61f7c16884801bc42304dd539b0ef8b9f7e10d44",
                    "7a15c91f339b6a85a3e28841525d151bfe5f2d2cd42720916ae7354e43dd75a5")),
                new Fixture(new String[] {
                    "................", "................", "................", "................",
                    "................", "................", "................", "................",
                    "................", "................"
                }, List.of(
                    "2425c5b1f2298cae0578f16512d73fc3cf76c86ed6f3079f6117bbe6d9de5fc6",
                    "2425c5b1f2298cae0578f16512d73fc3cf76c86ed6f3079f6117bbe6d9de5fc6",
                    "25f99bb1f3d5ad9ba59e6e5918c8095d3c10125836ddab6f1d264b28fb08f367",
                    "25f99bb1f3d5ad9ba59e6e5918c8095d3c10125836ddab6f1d264b28fb08f367",
                    "25f99bb1f3d5ad9ba59e6e5918c8095d3c10125836ddab6f1d264b28fb08f367")),
                new Fixture(new String[] {
                    "~~~~~~~~~~~~~~~~", "~~~~~~~~~~~~~~~~", "~~~~~~~~~~~~~~~~", "~~~~~~~~~~~~~~~~",
                    "~~~~~~~~~~~~~~~~", "~~~~~~~~~~~~~~~~", "~~~~~~~~~~~~~~~~", "~~~~~~~~~~~~~~~~",
                    "~~~~~~~~~~~~~~~~", "~~~~~~~~~~~~~~~~"
                }, List.of(
                    "1b32a8178f0e2944cb120778694b838280a95ce69f159aa3b9ae6cdd6a38136c",
                    "1b32a8178f0e2944cb120778694b838280a95ce69f159aa3b9ae6cdd6a38136c",
                    "25f99bb1f3d5ad9ba59e6e5918c8095d3c10125836ddab6f1d264b28fb08f367",
                    "25f99bb1f3d5ad9ba59e6e5918c8095d3c10125836ddab6f1d264b28fb08f367",
                    "25f99bb1f3d5ad9ba59e6e5918c8095d3c10125836ddab6f1d264b28fb08f367")),
                new Fixture(new String[] {
                    "~~r...f........~", ".~r..hm........~", "................", "................",
                    "....~...........", "................", "................", "................",
                    "................", "...............~"
                }, List.of(
                    "823c07535aa184d6e096b88faffc57b863dc9ae7741d0c640a321e5d400a0310",
                    "bf7ea240c2a406b823451667978b9c048300d7c10d4bcd8112dbd35a8774aa69",
                    "4f3e734ed36e00b6399f5c265b77eda5095a5260bcbe7d1ea07b58105db758f0",
                    "8a9493823eec0b72b942cde97c80ad9aa178ffcfad0c66a295c4da451fbd097a",
                    "145631006b37fc3e7a0fab446bbcc750e67ddc333bdaa865d2e3e2f2b10b85dd")),
                new Fixture(new String[] {
                    ".~.~.~.~.~.~.~.~", "~.~.~.~.~.~.~.~.", ".~.~.~.~.~.~.~.~", "~.~.~.~.~.~.~.~.",
                    ".~.~.~.~.~.~.~.~", "~.~.~.~.~.~.~.~.", ".~.~.~.~.~.~.~.~", "~.~.~.~.~.~.~.~.",
                    ".~.~.~.~.~.~.~.~", "~.~.~.~.~.~.~.~."
                }, List.of(
                    "5ff2831a896729440bdcc80fd18892a214f47bfb2ce355bb4caedcf10356f4bf",
                    "b013f406ff3c76500cdb5915c9e91bce24ea5afbf5ca9e0db9cc4fd9e30bd6d9",
                    "25f99bb1f3d5ad9ba59e6e5918c8095d3c10125836ddab6f1d264b28fb08f367",
                    "25f99bb1f3d5ad9ba59e6e5918c8095d3c10125836ddab6f1d264b28fb08f367",
                    "25f99bb1f3d5ad9ba59e6e5918c8095d3c10125836ddab6f1d264b28fb08f367")),
                new Fixture(new String[] {
                    "~~~~~~~~........", "~~~~~~~~........", "~~~~~~~~........", "~~~~~~~~........",
                    "~~~~~~~~........", "~~~~~~~~........", "~~~~~~~~........", "~~~~~~~~........",
                    "~~~~~~~~........", "~~~~~~~~........"
                }, List.of(
                    "b7121ed0f0ff7517706a0e2b9053ca2432e75f4ae672796645bb1dfb8569e163",
                    "9e393c273fcf1fdd5f1a4933f3bcf94f298327b3544df8498a8f6414b07fd798",
                    "25f99bb1f3d5ad9ba59e6e5918c8095d3c10125836ddab6f1d264b28fb08f367",
                    "25f99bb1f3d5ad9ba59e6e5918c8095d3c10125836ddab6f1d264b28fb08f367",
                    "25f99bb1f3d5ad9ba59e6e5918c8095d3c10125836ddab6f1d264b28fb08f367")),
                new Fixture(new String[] {
                    "..rhf~.~rrh~r~~~", ".f~f..r.~fh.m~.m", ".~h.frfffh.rmhh~", ".fm~.rrf..m.hf..",
                    ".rfr~rrrm~rr~fmm", "ffmm.rh~~f~mr~~f", "m.rmrf.mffr~fhm~", "~m~~..hrhmf.hmfm",
                    "f~hf~h..f..ffm~f", "h~fm~~rhrmfm~fhm"
                }, List.of(
                    "774677a2890ae94fe330f6ff7504c6c10ba0f684f995229b375c28affc8d6860",
                    "9918cf5e31e0a04e8c9d436d3d18867d10940bbb1c67357685b9b339dc8c6c60",
                    "b3da9a24145515e2efd7a9c5c27b8988db2336fbbc691f1675ae04eab9c5b2ae",
                    "c38bdec8cc09ee8733eafac72089dad5f51096bc78bb65c40240b933a019ccf5",
                    "78095b749f9f22ec467850a3c51bba510b8595690ddcb9e1a035ac9e4ead8f21")));


    private ShoreOracleFixtures() {
    }

    static List<Fixture> cases() {
        return FIXTURES;
    }

    record Fixture(String[] rows, List<String> hashes) {
        ShoreSource source() {
            return new ShoreSource(rows[0].length(), rows.length, (x, y) -> switch (rows[y].charAt(x)) {
                case '~' -> Terrain.WATER;
                case 'r' -> Terrain.RIVER;
                case 'h' -> Terrain.HILLS;
                case 'm' -> Terrain.MOUNTAINS;
                case 'f' -> Terrain.FOREST;
                default -> Terrain.PLAIN;
            });
        }
    }
}
