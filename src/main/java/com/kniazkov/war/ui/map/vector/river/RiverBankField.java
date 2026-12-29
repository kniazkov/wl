package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.util.Arrays;

/** Ленивый кеш шести Float32 отсчётов одной полосы. */
final class RiverBankField implements RiverBankSamples {
    private static final int WIDTH = 6;
    private static final int DISTANCE = 0;
    private static final int INLAND = 1;
    private static final int HILL = 2;
    private static final int STONE = 3;
    private static final int WOOD = 4;
    private static final int BANK = 5;
    private final RiverLandscapeField landscape;
    private final RiverMaterials materials;
    private final ShorePlan plan;
    private final float[] data;

    RiverBankField(RiverLandscapeField landscape, ShorePlan plan) {
        this.landscape = landscape;
        this.plan = plan;
        materials = landscape.materials(plan);
        data = new float[Math.multiplyExact(WIDTH, Math.multiplyExact(plan.width(), plan.height()))];
        Arrays.fill(data, Float.NaN);
    }

    private int offset(int x, int y) {
        if (x < plan.left() || x >= plan.right() || y < plan.top() || y >= plan.bottom()) {
            throw new IndexOutOfBoundsException("Отсчёт речного декора вне полосы");
        }
        return WIDTH * ((y - plan.top()) * plan.width() + x - plan.left());
    }

    private float value(int x, int y, int member) {
        int i = offset(x, y);
        if (Float.isNaN(data[i + member])) {
            if (member == BANK) {
                data[i + BANK] = materials.value(RiverMaterial.BANK, x, y);
            } else {
                RiverCancellation.check();
                var p = materials.field().sample(x, y);
                data[i + DISTANCE] = p.distance();
                data[i + INLAND] = p.inland();
                data[i + HILL] = p.weights().hill();
                data[i + STONE] = p.weights().stone();
                data[i + WOOD] = p.weights().wood();
            }
        }
        return data[i + member];
    }

    @Override
    public float distance(int x, int y) {
        return value(x, y, DISTANCE);
    }

    @Override
    public float inland(int x, int y) {
        return value(x, y, INLAND);
    }

    @Override
    public float hill(int x, int y) {
        return value(x, y, HILL);
    }

    @Override
    public float stone(int x, int y) {
        return value(x, y, STONE);
    }

    @Override
    public float wood(int x, int y) {
        return value(x, y, WOOD);
    }

    @Override
    public float bank(int x, int y) {
        return value(x, y, BANK);
    }

    @Override
    public double noise(double x, double y) {
        return landscape.waveNoise(x, y);
    }

    double sign(double x, double y) {
        return distance(Math.toIntExact(Math.round(x)), Math.toIntExact(Math.round(y)));
    }
}
