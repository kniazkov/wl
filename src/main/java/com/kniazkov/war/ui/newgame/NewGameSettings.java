package com.kniazkov.war.ui.newgame;

import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.newgame.MapOptions;
import com.kniazkov.war.core.newgame.MapOptions.Density;
import com.kniazkov.war.core.newgame.MapOptions.Size;
import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.newgame.TerrainShares;
import com.kniazkov.war.core.newgame.TerrainShares.Group;
import com.kniazkov.war.core.side.Side;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Модель одного окна новой партии. Меняется только потоком интерфейса. */
public final class NewGameSettings {
    private final EnumMap<Side, Control> players = new EnumMap<>(Side.class);
    private Size size = MapOptions.DEFAULT.size();
    private Density castles = MapOptions.DEFAULT.castles();
    private Density ruins = MapOptions.DEFAULT.ruins();
    private Geography geography = MapOptions.DEFAULT.geography();
    private TerrainShares shares = MapOptions.DEFAULT.shares();
    private Group selected;
    private TerrainShares origin = shares;

    /** Открывает новую настройку со всеми выключенными сторонами и исходной картой. */
    public NewGameSettings() {
    }

    /** Положение переключателя цвета. */
    public enum Control {
        /** Цвет не участвует. */
        OFF,
        /** Единственная сторона человека. */
        HUMAN,
        /** Самостоятельный соперник. */
        COMPUTER
    }

    /**
     * Читает состояние переключателя.
     * @param side цвет
     * @return кто управляет этой стороной
     */
    public Control control(Side side) {
        return players.getOrDefault(Objects.requireNonNull(side), Control.OFF);
    }

    /**
     * Назначает участника. При переносе человека прежний цвет выключается.
     * @param side цвет
     * @param control положение переключателя
     */
    public void assign(Side side, Control control) {
        Objects.requireNonNull(side);
        switch (control) {
            case OFF -> players.remove(side);
            case HUMAN -> {
                players.values().remove(Control.HUMAN);
                players.put(side, control);
            }
            case COMPUTER -> players.put(side, control);
        }
    }

    /** {@return требуется ли выбрать цвет человека} */
    public boolean needsHuman() {
        return !players.containsValue(Control.HUMAN);
    }

    /** {@return требуется ли добавить соперника} */
    public boolean needsOpponent() {
        return !players.containsValue(Control.COMPUTER);
    }

    /** {@return можно ли нажать «Начать»} */
    public boolean canStart() {
        return !needsHuman() && !needsOpponent();
    }

    /** {@return текущие настройки с учётом видимости регуляторов плотности} */
    public MapOptions map() {
        return new MapOptions(size, geography, shares, castles, ruins);
    }

    /**
     * Меняет размер без потери выбранных ранее плотностей.
     * @param value новый размер
     */
    public void resize(Size value) {
        size = Objects.requireNonNull(value);
    }

    /** {@return видны ли оба переключателя плотности} */
    public boolean densityVisible() {
        return size != Size.SMALL;
    }

    /**
     * Меняет плотности на среднем или большом поле.
     * @param castleDensity замки
     * @param ruinsDensity руины
     */
    public void densities(Density castleDensity, Density ruinsDensity) {
        if (!densityVisible()) {
            throw new IllegalStateException("На малой карте число замков и руин фиксировано");
        }
        Objects.requireNonNull(castleDensity);
        ruins = Objects.requireNonNull(ruinsDensity);
        castles = castleDensity;
    }

    /**
     * Выбирает доступный тип карты, не меняя доли.
     * @param value география
     * @throws IllegalArgumentException если воды недостаточно
     */
    public void select(Geography value) {
        if (!value.available(shares)) {
            throw new IllegalArgumentException("Недостаточно воды для выбранной географии");
        }
        geography = value;
    }

    /**
     * Повторные перемещения одного регулятора считаем от начала серии изменений.
     * @param group изменяемая доля
     * @param percent новое значение в процентах
     * @return сброшенный тип карты для показа причины, если он стал недоступен
     */
    public Optional<Geography> adjust(Group group, int percent) {
        TerrainShares base = selected == group ? origin : shares;
        shares = base.adjust(group, percent);
        origin = base;
        selected = group;
        if (geography.available(shares)) {
            return Optional.empty();
        }
        Geography previous = geography;
        geography = Geography.RANDOM;
        return Optional.of(previous);
    }

    /**
     * Фиксирует параметры без запуска генератора. После отмены можно вернуться к тем же регуляторам.
     * @return независимый снимок с участниками в порядке хода
     * @throws IllegalStateException если начать игру пока нельзя
     */
    public NewGame snapshot() {
        if (!canStart()) {
            throw new IllegalStateException("Выберите человека и соперников");
        }
        Side human = players.entrySet().stream().filter(entry -> entry.getValue() == Control.HUMAN)
                .findFirst().orElseThrow().getKey();
        return new NewGame(map(), human, List.copyOf(players.keySet()));
    }
}
