package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.contour.ContourSample;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

/** Один материал доступен за раз, временная ссылка не становится постоянным полем. */
class ShoreMaterialWorkspaceTest {
    @Test
    void oneBufferReusedInBothOrdersAndOldViewsFail() {
        var line = new Shoreline(ShoreBaseTest.topology(64));
        var materials = line.materials(new ShorePlan(12, 13, 83, 79));
        var workspace = materials.workspace();
        var stale = new AtomicReference<ContourSample>();
        for (var material : ShoreMaterial.values()) {
            workspace.withMaterial(material, view -> {
                compare(materials, material, view);
                stale.set(view);
            });
            assertThrows(IllegalStateException.class, () -> stale.get().value(12, 13));
        }
        for (int i = ShoreMaterial.values().length - 1; i >= 0; i--) {
            var material = ShoreMaterial.values()[i];
            workspace.withMaterial(material, view -> {
                assertThrows(IllegalStateException.class, () -> stale.get().value(12, 13));
                compare(materials, material, view);
            });
        }
    }

    @Test
    void reentrancyFailureAndCancellationReleaseLease() {
        var line = new Shoreline(ShoreBaseTest.topology(64));
        var materials = line.materials(new ShorePlan(0, 0, 50, 51));
        var workspace = materials.workspace();
        workspace.withMaterial(ShoreMaterial.BANK, view -> assertThrows(IllegalStateException.class,
                () -> workspace.withMaterial(ShoreMaterial.SAND, ignored -> fail("Повторный захват"))));
        assertThrows(IllegalArgumentException.class, () -> workspace.withMaterial(ShoreMaterial.CLIFF, view -> {
            throw new IllegalArgumentException("Ошибка потребителя");
        }));
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class,
                    () -> workspace.withMaterial(ShoreMaterial.SURF, ignored -> fail("Отменённый результат")));
        } finally {
            Thread.interrupted();
        }
        workspace.withMaterial(ShoreMaterial.DEPTH, view -> compare(materials, ShoreMaterial.DEPTH, view));
    }

    @Test
    void differentThreadCannotReadOrAcquireActiveWorkspace() {
        var line = new Shoreline(ShoreBaseTest.topology(64));
        var materials = line.materials(new ShorePlan(0, 0, 20, 20));
        var workspace = materials.workspace();
        workspace.withMaterial(ShoreMaterial.BANK, view -> CompletableFuture.runAsync(() -> {
            assertThrows(IllegalStateException.class, () -> view.value(0, 0));
            assertThrows(IllegalStateException.class,
                    () -> workspace.withMaterial(ShoreMaterial.SAND, ignored -> fail("Чужой захват")));
        }).join());
        workspace.withMaterial(ShoreMaterial.DEPTH, view -> compare(materials, ShoreMaterial.DEPTH, view));
    }

    private static void compare(ShoreMaterials materials, ShoreMaterial material, ContourSample view) {
        var plan = materials.shore().plan();
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                assertEquals(materials.value(material, x, y), view.value(x, y));
            }
        }
    }
}
