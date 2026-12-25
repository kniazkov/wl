package com.kniazkov.war.ui.newgame;

import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.newgame.MapOptions;
import com.kniazkov.war.core.newgame.MapOptions.Density;
import com.kniazkov.war.core.newgame.MapOptions.Size;
import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.newgame.TerrainShares;
import com.kniazkov.war.core.newgame.TerrainShares.Group;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.ui.newgame.NewGameSettings.Control;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Настройки одной партии до нажатия «Начать». */
final class NewGameSettingsTest {
    @Test
    void allowsAllComputerSeatsAndMovesTheOnlyHuman() {
        var settings = new NewGameSettings();
        assertFalse(settings.spectating());
        assertFalse(settings.canStart());
        assertThrows(IllegalStateException.class, settings::snapshot);
        for (Side side : Side.values()) {
            assertEquals(Control.OFF, settings.control(side));
            settings.assign(side, Control.COMPUTER);
        }
        assertTrue(settings.canStart());
        assertTrue(settings.spectating());
        assertTrue(settings.snapshot().human().isEmpty());
        assertEquals(List.of(Side.values()), settings.snapshot().sides());
        settings.assign(Side.RED, Control.HUMAN);
        assertEquals(List.of(Side.values()), settings.snapshot().sides());
        settings.assign(Side.BLUE, Control.HUMAN);
        assertEquals(Control.OFF, settings.control(Side.RED));
        assertEquals(Optional.of(Side.BLUE), settings.snapshot().human());
        assertFalse(settings.spectating());
        settings.assign(Side.BLUE, Control.COMPUTER);
        assertTrue(settings.spectating());
    }

    @Test
    void frozenSettingsKeepTurnOrderAfterEditingOrCancelling() {
        var settings = new NewGameSettings();
        settings.assign(Side.BLUE, Control.HUMAN);
        assertFalse(settings.canStart());
        settings.assign(Side.RED, Control.COMPUTER);
        assertTrue(settings.canStart());
        NewGame game = settings.snapshot();
        settings.assign(Side.RED, Control.OFF);
        settings.adjust(Group.WATER, 40);
        assertFalse(settings.canStart());
        assertEquals(List.of(Side.RED, Side.BLUE), game.sides());
        assertEquals(MapOptions.DEFAULT, game.map());
        assertThrows(UnsupportedOperationException.class, () -> game.sides().clear());
        assertEquals(MapOptions.DEFAULT, new NewGameSettings().map());
    }

    @Test
    void checksProgrammaticInputAsWellAsSwitches() {
        var list = new ArrayList<>(List.of(Side.BLUE, Side.RED));
        NewGame game = new NewGame(MapOptions.DEFAULT, Side.RED, list);
        list.clear();
        assertEquals(List.of(Side.RED, Side.BLUE), game.sides());
        assertThrows(IllegalArgumentException.class, () -> new NewGame(game.map(), Side.BLACK, game.sides()));
        assertThrows(IllegalArgumentException.class, () ->
                new NewGame(game.map(), Optional.empty(), List.of(Side.BLUE)));
        assertThrows(IllegalArgumentException.class, () ->
                new NewGame(game.map(), Optional.empty(), List.of(Side.BLUE, Side.BLUE)));
        assertThrows(IllegalArgumentException.class, () -> new NewGame(game.map(), Side.RED, List.of(Side.RED)));
        assertThrows(IllegalArgumentException.class, () ->
                new NewGame(game.map(), Side.RED, List.of(Side.RED, Side.RED)));
    }

    @Test
    void smallMapsIgnoreDensitiesAndRestoreEachChoiceOnReturn() {
        var settings = new NewGameSettings();
        settings.densities(Density.LOW, Density.HIGH);
        settings.resize(Size.SMALL);
        assertFalse(settings.densityVisible());
        assertEquals(new MapOptions(Size.SMALL, Geography.RANDOM, TerrainShares.DEFAULT,
                Density.MEDIUM, Density.MEDIUM), settings.map());
        assertThrows(IllegalStateException.class, () -> settings.densities(Density.HIGH, Density.LOW));
        settings.resize(Size.LARGE);
        assertTrue(settings.densityVisible());
        assertEquals(Density.LOW, settings.map().castles());
        assertEquals(Density.HIGH, settings.map().ruins());
    }

    @Test
    void draggingUsesTheOriginalSharesUntilAnotherSliderIsChosen() {
        var settings = new NewGameSettings();
        settings.adjust(Group.WATER, 30);
        settings.adjust(Group.WATER, 35);
        settings.adjust(Group.WATER, 40);
        assertEquals(new TerrainShares(45, 40, 5, 10), settings.map().shares());
        settings.adjust(Group.WATER, 25);
        assertEquals(TerrainShares.DEFAULT, settings.map().shares());
        settings.adjust(Group.WATER, 30);
        assertThrows(IllegalArgumentException.class, () -> settings.adjust(Group.FORESTS, 32));
        settings.adjust(Group.WATER, 35);
        assertEquals(new TerrainShares(45, 35, 5, 15), settings.map().shares());
        settings.adjust(Group.PLAINS, 50);
        assertEquals(new TerrainShares(50, 30, 5, 15), settings.map().shares());
    }

    @Test
    void geographyIsRecheckedEvenWhenAnotherSliderReducedWater() {
        var settings = new NewGameSettings();
        settings.select(Geography.ARCHIPELAGO);
        assertEquals(Optional.of(Geography.ARCHIPELAGO), settings.adjust(Group.PLAINS, 55));
        assertEquals(20, settings.map().shares().water());
        assertEquals(Geography.RANDOM, settings.map().geography());
        assertThrows(IllegalArgumentException.class, () -> settings.select(Geography.ARCHIPELAGO));
        settings.select(Geography.CONTINENTS);
        assertTrue(settings.adjust(Group.WATER, 10).isEmpty());
        assertEquals(Geography.CONTINENTS, settings.map().geography());
        assertEquals(Optional.of(Geography.CONTINENTS), settings.adjust(Group.WATER, 5));
        assertEquals(Geography.RANDOM, settings.map().geography());
        settings.adjust(Group.WATER, 25);
        assertEquals(Geography.RANDOM, settings.map().geography());
    }
}
