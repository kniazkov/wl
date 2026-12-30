package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.awt.Rectangle;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.zip.GZIPInputStream;

/** Три утверждённые сцены: порядок клеток и береговой снимок непосредственно из JavaScript. */
final class SwampReference {
    static final ShorePlan PLAN = new ShorePlan(-4, -4, 581, 365);

    private SwampReference() {
    }

    static List<String> lines(String name) throws IOException {
        try (var input = Objects.requireNonNull(SwampReference.class.getResourceAsStream("/swamp/" + name))) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
    }

    static SwampField field(int mode) throws IOException {
        return sequence(mode).field();
    }

    static Sequence sequence(int mode) throws IOException {
        var cells = cells(mode);
        float[] distances = new float[PLAN.width() * PLAN.height()];
        try (var raw = Objects.requireNonNull(SwampReference.class.getResourceAsStream("/swamp/shore-" + mode
                + ".f32.gz.b64"))) {
            var packed = Base64.getMimeDecoder().decode(raw.readAllBytes());
            try (var input = new GZIPInputStream(new ByteArrayInputStream(packed))) {
                ByteBuffer.wrap(input.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(distances);
            }
        }
        // Oracle сохраняет исходный последовательный поток и порядок marshCells,
        // а использует те же рабочие примитивы поля, что и региональный художник.
        var random = new SwampRandom(2893 + mode * 7821);
        var noise = new SwampNoise(random);
        var patches = cells.stream().map(cell -> SwampPatch.generate(cell.x(), cell.y(), random)).toList();
        var field = SwampField.calculate(PLAN, new SwampSampler(noise, (x, y) -> distance(distances, x, y), false),
                patches, new Rectangle(-3, -3, 583, 367));
        return new Sequence(field, random, cells);
    }

    private static float distance(float[] distances, double x, double y) {
        float value = distances[((int) y + 4) * PLAN.width() + (int) x + 4];
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException("Неожиданный запрос к oracle берега");
        }
        return value;
    }

    static List<Cell> cells(int mode) throws IOException {
        var columns = lines("scenes.tsv").get(mode).split("\\t");
        return Arrays.stream(columns[1].split(";")).map(SwampReference::cell).toList();
    }

    static LandscapeGeometry geography(int mode) throws IOException {
        var rows = lines("scenes.tsv").get(mode).split("\\t")[2].split("/");
        var builder = new WorldMapBuilder(64);
        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length(); x++) {
                builder.terrain(new Cell(x, y), terrain(rows[y].charAt(x)));
            }
        }
        return new LandscapeGeometry(builder.build());
    }

    record Sequence(SwampField field, SwampRandom random, List<Cell> cells) {
    }

    private static Cell cell(String value) {
        var pair = value.split(",");
        return new Cell(Integer.parseInt(pair[0]), Integer.parseInt(pair[1]));
    }

    private static Terrain terrain(char code) {
        return switch (code) {
            case 's' -> Terrain.SWAMP;
            case '~' -> Terrain.WATER;
            case 'r' -> Terrain.RIVER;
            case 'h' -> Terrain.HILLS;
            case 'm' -> Terrain.MOUNTAINS;
            case 'f' -> Terrain.FOREST;
            default -> Terrain.PLAIN;
        };
    }
}
