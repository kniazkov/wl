package com.kniazkov.war.ui.map.vector.hill;

import java.util.List;

/** Хеши геометрических сегментов в видимой области из точного pinned contour(). */
final class ContourOracleFixtures {
    private ContourOracleFixtures() {
    }

    static List<Band> scene(int mode) {
        return switch (mode) {
            case 0 -> ridge();
            case 1 -> separate();
            case 2 -> valley();
            default -> throw new IllegalArgumentException("Неизвестная сцена");
        };
    }

    private static List<Band> ridge() {
        var bands = new java.util.ArrayList<>(ridgeShadow());
        bands.addAll(ridgeLight());
        return List.copyOf(bands);
    }

    private static List<Band> ridgeShadow() {
        return List.of(
                new Band(-1, 1, 12421,
                        "7d52cf9401f2079de6af730364a2aead7d931c9de86d94752ed160f31f65142c"),
                new Band(-1, 2, 11692,
                        "53aba9d11f6039c3fef209a630205c193ec4ed9b3fcc89242f1792e7cc809c28"),
                new Band(-1, 3, 10302,
                        "8b92ffc1afff16a571b492859775f6360c83bc4a355c78d845511a7101e6994a"),
                new Band(-1, 4, 9058,
                        "93a84a4ab14648d80b7235840a1bb0a2fbac10242da7f8f9fb897cb85925aea9"),
                new Band(-1, 5, 8224,
                        "23674d9bd616da9d3552c39caf8a5659eec28fd2641c77fccf70a9acf3a589b8"),
                new Band(-1, 6, 7513,
                        "18875664e430cc68d93d0414c608d73ab23c33c0322c26f618ed112ad662a7fe"),
                new Band(-1, 7, 6558,
                        "1ca3b014a8a56cfd7867f3612cc3e067fdb4c95899b6a16652f5ffc025a3822e"),
                new Band(-1, 8, 5490,
                        "2b68035a0c61f51e1b574ceb0f86fadf77cdb260b52f6485ec7897ac9fd5d5b5"),
                new Band(-1, 9, 4303,
                        "d9ee2f66d7559ad7aa06fe5e33f10ddb77d4673287df16f17dfb271138a6ea1b"),
                new Band(-1, 10, 3308,
                        "f85c09b6130aab0276ddd83c5c7014f667b105568f435d61480af3294a5e2145"),
                new Band(-1, 11, 2080,
                        "5838ea4f6acfeb4f8933a32a8105cbdc523a470c934d4c9378965cb47413f597"));
    }

    private static List<Band> ridgeLight() {
        return List.of(
                new Band(1, 1, 10792,
                        "a021263b81cae8bcf3c374c2b5a9e9434190f5c12b039a10393bec1d92f628cc"),
                new Band(1, 2, 8694,
                        "dcde3e7aa18949ba181218383e57b4b0b8dd3c35755039f91d538756558aa786"),
                new Band(1, 3, 7613,
                        "c0779983eb94db5c96b50d0d57b5d5e9cb6e6121a0646cc838df178b5d60a56e"),
                new Band(1, 4, 6933,
                        "37745174f2bfc82b4189f527553b5f32ddb9a2aa6a5d173d82cae8e9a9e7449d"),
                new Band(1, 5, 6298,
                        "ef81a1f1b8a27f2ee2154f4cbb7a425d33e0d3c7ca74e3230c943cafd52d6ff5"),
                new Band(1, 6, 5513,
                        "3eacfc0f7e1ccced78d40ddf6862104f02b17d90426f6a375e6db153faa108ae"),
                new Band(1, 7, 4642,
                        "fcb7f0aeafc1570146e6ea2faa33871a0bf9f9d5ab570bdc5e60117ef61547fc"),
                new Band(1, 8, 3548,
                        "acc0726598c8214da6a12d2ba4d12270b9132d853020b6255a70072b22a60721"),
                new Band(1, 9, 2176,
                        "07c6e7667bfb3be0f57a686394a23ec9e16544dbb33cc3dfbb650ed4ccc0495a"),
                new Band(1, 10, 1096,
                        "7a346be8b7574b3a6dfbba5e225430d0338d262637ef6ebb41b4593713eb7768"),
                new Band(1, 11, 486,
                        "1868950466d05617dd964f69ec4059d31c2129e8981c7a4cfa995a6043c6e939"));
    }

    private static List<Band> separate() {
        var bands = new java.util.ArrayList<>(separateShadow());
        bands.addAll(separateLight());
        return List.copyOf(bands);
    }

    private static List<Band> separateShadow() {
        return List.of(
                new Band(-1, 1, 5924,
                        "1e8718b4e8124827598b62caa46bca8717af4835f80c04100fbee7e6178af480"),
                new Band(-1, 2, 5370,
                        "00a31028d903e5de13a2d0a02130e2c1d37fed77f6b3ce0a4805742b825ae662"),
                new Band(-1, 3, 4624,
                        "f666c1312b6a57d5c27f3a386a707c2e535e4aee8465f547c3453a943cefee69"),
                new Band(-1, 4, 3876,
                        "90c39484e9d409798f7d817a8835c0ac262bb7553a47c5cde516ab1733e056cd"),
                new Band(-1, 5, 3370,
                        "65b8ef5ba0551ca93e0cd04162419e7bed9dd82b1809a2396c6228458ae1a772"),
                new Band(-1, 6, 2958,
                        "7f8d6e62da4877209968005270561ea7f00b42cb2d8b2ca359fa7ded5eea119c"),
                new Band(-1, 7, 2554,
                        "b2ff57de90cf17b36d2a6e5a8f2d1b33e25cf3b3452fcd7d5a1746cdb6c86912"),
                new Band(-1, 8, 2018,
                        "3556aec014393b2a03045594b7eaf8822092c8ba17cd2080c9efb1a3f6cdebe5"),
                new Band(-1, 9, 1402,
                        "d96c585b594eae478426d68c13a51fb132c6a4e96f303eee35ceb9db4f12c68a"),
                new Band(-1, 10, 804,
                        "2b27ae83ac45313c46b5c81bc5d4aa1e4091b9d41e34dc07865f76b4db2b6a50"),
                new Band(-1, 11, 430,
                        "175799f9de123244d2d281f22d3d0bf457bd0f9fe65ec345388aedce823a90d7"));
    }

    private static List<Band> separateLight() {
        return List.of(
                new Band(1, 1, 4928,
                        "2012d67e36df99aba60d140afbdc7b9f748bae59c29c581282ec43be2f3edd2e"),
                new Band(1, 2, 3882,
                        "eebfd5ee8f89dd473d83caa34891b0ee6948910641d2e50db7323e2fef8a9006"),
                new Band(1, 3, 3286,
                        "ad147d2342b2862b1439c90e751b49d0e1a011384e292598ed175c18b53328ad"),
                new Band(1, 4, 2870,
                        "84bbddc080378702647cada1a09b8701e2f295681f1f63c4acdeefcb14e2584f"),
                new Band(1, 5, 2518,
                        "b8984f67512d1a56e32fee5807725db9aeae1360b4bde32becd133078ae884d1"),
                new Band(1, 6, 2148,
                        "230192ab4b3eb131ef18254f37ece1f08ccb6be1efb34bf10debed204aad8be8"),
                new Band(1, 7, 1702,
                        "f102b4f031834911e36708f9df597f3625baf4e3244196c8d7ed0e1f030ab6b8"),
                new Band(1, 8, 1132,
                        "7d6ddc6c303a24c59904756e3887ab1ca4af6776cd57d9cf241eefc8198220aa"),
                new Band(1, 9, 458,
                        "cee98146e73d85fa871885be44c7df6d68df8b801442d2349b39f7eab4942336"),
                new Band(1, 10, 94,
                        "0a818039d2a3c16c5c2ede71bb5b13e73acd3fca0d504d37629a3017bf972f32"),
                new Band(1, 11, 28,
                        "98ef103227d4f5b58f8edacc78175fe21a93fe4b5603cafc625f37ad4bee5403"));
    }

    private static List<Band> valley() {
        var bands = new java.util.ArrayList<>(valleyShadow());
        bands.addAll(valleyLight());
        return List.copyOf(bands);
    }

    private static List<Band> valleyShadow() {
        return List.of(
                new Band(-1, 1, 15623,
                        "7d034eecddf28f0838ef68e75d5c6e8fa0279b5dd6cffbc5e97ddcfce553c726"),
                new Band(-1, 2, 14640,
                        "6b23d4c380a09d98b5b115c21b3b8848688d9bba8baa880f6fee734cc7c53b4a"),
                new Band(-1, 3, 12728,
                        "8a4b120a5724139199a17f387feaf01ad78dd919ad782b15aa1c4036c30899b1"),
                new Band(-1, 4, 10750,
                        "fd1ca564ff886439d311faa851bf8e3a008d91de1b9d3679758270c2e3af838a"),
                new Band(-1, 5, 9678,
                        "58d248a63db39529d2a3893326032410938c53b9e246dcefd6061382befae362"),
                new Band(-1, 6, 8640,
                        "85abd92169e9cf8bdb8f776f9a73accd663a80214437d59fef902aabc2446353"),
                new Band(-1, 7, 7675,
                        "d74184580933229f4e98e87ea7147959e874cc0191ca6b7a3295e2c5a609aae0"),
                new Band(-1, 8, 6475,
                        "8d04f8fa54ad8db9863051f21b3a0bd34a7ce10955be5080947dee35a34ca40b"),
                new Band(-1, 9, 5060,
                        "5887b8e5979527cc8fff6a373498ef5a4380a12af41a62fe4c497837e0146573"),
                new Band(-1, 10, 3784,
                        "6f383b6677fe40f33c9174f2d760874908630f323f72e7f5371b09949d13e55b"),
                new Band(-1, 11, 2142,
                        "f1c7b54157f0b51effe6d5a0012769671152596435530a4a79278da223138709"));
    }

    private static List<Band> valleyLight() {
        return List.of(
                new Band(1, 1, 12828,
                        "bed49fc318d1bdb4cb699c00e453b78a592ffb82866a4bf5414db62075a20391"),
                new Band(1, 2, 10258,
                        "116fc49ca2b80fae6c8979e68661c75f1dec2fcac7156e60907003d2c439a904"),
                new Band(1, 3, 8889,
                        "71642199498bc78ada1d48a6c9b9973a72a6dad412e69344262bd1c077d95b87"),
                new Band(1, 4, 8045,
                        "05cf9bb5c799d1890a6dfd28004bc4ab26845c67184eed2bb72c02250c9b0060"),
                new Band(1, 5, 7288,
                        "e68218e7bde7bb03711a793397b279a1f078fa981a636cb0595be78d7ffb2378"),
                new Band(1, 6, 6420,
                        "dbb3eb43d73fd0112d6f7a5f648504933a5b0db9aa60e1d997e320de0ff9dda4"),
                new Band(1, 7, 5359,
                        "a4b681074df45b23c1f42c273e99b040de3dfd4cb28933c099944e7b44823b85"),
                new Band(1, 8, 3946,
                        "da259781d0d19e25613031b9a0f16b430568edb84935461145c6c01745353021"),
                new Band(1, 9, 2448,
                        "f25108268b7d1b9d50626e53fa7077892a2a3c7e16e5d1d333104fcc4285e512"),
                new Band(1, 10, 1316,
                        "de6652e39521fc63bfbc5e13ffe2a3e206f92528336c74428b38b360a224a797"),
                new Band(1, 11, 662,
                        "5efad0b393c0ea830c9c0f2819ee37f488ea790572e341be7c90d6bb89bf936c"));
    }

    record Band(int direction, int level, int count, String digest) {
    }
}
