package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.water.ShoreMaterial;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleSupplier;

/** Девять независимых численных материалов русла из river.html. */
public enum RiverMaterial {
    /** Выступающий береговой вал. */
    BANK(ShoreMaterial.BANK),
    /** Песчаная кромка. */
    SAND(ShoreMaterial.SAND),
    /** Каменный обрыв. */
    CLIFF(ShoreMaterial.CLIFF),
    /** Тёмная граница леса. */
    FRINGE(ShoreMaterial.FRINGE),
    /** Глубина с продольным течением. */
    DEPTH(ShoreMaterial.DEPTH),
    /** Контактная тень берега. */
    SHADE(ShoreMaterial.SHADE),
    /** Прибой преимущественно открытой воды. */
    SURF(ShoreMaterial.SURF),
    /** Отброшенная тень уступов. */
    CAST(null),
    /** Освещённая поверхность промежутков между тенями. */
    GLOSS(null);

    private final ShoreMaterial sea;

    RiverMaterial(ShoreMaterial sea) {
        this.sea = sea;
    }

    ShoreMaterial sea() {
        return sea;
    }

    boolean waterOnly() {
        return ordinal() >= DEPTH.ordinal();
    }

    double evaluate(RiverMaterialPoint p, DoubleBinaryOperator noise, DoubleSupplier shadow) {
        if (p.distance() < -23 || waterOnly() && p.distance() < 0) {
            return 0;
        }
        return waterOnly() ? water(p, noise, shadow) : bank(p, noise);
    }

    private double bank(RiverMaterialPoint p, DoubleBinaryOperator noise) {
        return switch (this) {
            case BANK -> RiverBankMaterial.bank(p, noise, 1.4);
            case SAND -> RiverBankMaterial.sand(p, noise);
            case CLIFF -> RiverBankMaterial.cliff(p, noise);
            case FRINGE -> RiverBankMaterial.fringe(p, noise);
            default -> throw new IllegalStateException("Нужен береговой материал");
        };
    }

    private double water(RiverMaterialPoint p, DoubleBinaryOperator noise, DoubleSupplier shadow) {
        return switch (this) {
            case DEPTH -> RiverWaterMaterial.depth(p, noise);
            case SHADE -> RiverWaterMaterial.shade(p, noise);
            case SURF -> RiverWaterMaterial.surf(p, noise);
            case CAST -> p.inland() > 0 ? RiverWaterMaterial.cast(p, noise, shadow.getAsDouble()) : 0;
            case GLOSS -> p.inland() > 0 ? RiverWaterMaterial.gloss(p, noise, shadow.getAsDouble()) : 0;
            default -> throw new IllegalStateException("Нужен водный материал");
        };
    }
}
