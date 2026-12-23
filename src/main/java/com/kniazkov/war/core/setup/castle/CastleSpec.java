package com.kniazkov.war.core.setup.castle;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.unit.UnitType;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Постоянные данные замка, заданные генератором. Налог доступен ядру и знающим его сторонам.
 * Все позиции партии используют одно описание этого замка.
 *
 * @param tax налог в золотых за раунд
 * @param products доступные типы войск в порядке строя, включая корабль для приморского замка
 * @param initialArtifact исходный артефакт нейтрального замка для справочника или пустое значение
 */
public record CastleSpec(int tax, List<UnitType> products, Optional<Bonus> initialArtifact) {
    private static final Set<Bonus> ARTIFACTS = Set.of(Bonus.COMMAND_1, Bonus.COMMAND_2,
            Bonus.DEFENSE_1, Bonus.DEFENSE_2, Bonus.DEFENSE_3);

    /**
     * Создаёт описание замка без исходного артефакта.
     *
     * @param tax налог в золотых за раунд
     * @param products доступные типы войск
     */
    public CastleSpec(int tax, List<UnitType> products) {
        this(tax, products, Optional.empty());
    }

    /**
     * Проверяет местные ограничения. Судоходность и распределение типов по карте проверяет генератор.
     *
     * @throws IllegalArgumentException если налог, артефакт или список не соответствуют правилам замка
     * @throws NullPointerException если отсутствует обязательное поле или один из типов
     */
    public CastleSpec {
        if (tax < 30 || tax > 40) {
            throw new IllegalArgumentException("Недопустимый налог замка " + tax);
        }
        Objects.requireNonNull(initialArtifact, "initialArtifact");
        if (initialArtifact.isPresent() && !ARTIFACTS.contains(initialArtifact.orElseThrow())) {
            throw new IllegalArgumentException("Недопустимый начальный артефакт замка");
        }
        products = List.copyOf(products);
        if (products.isEmpty() || products.size() > 4 || Set.copyOf(products).size() != products.size()) {
            throw new IllegalArgumentException("Нужно от одного до четырёх разных типов войск");
        }
        if (products.stream().anyMatch(type -> type.productionTime().isEmpty())) {
            throw new IllegalArgumentException("В списке есть тип, который замки не производят");
        }
        if (products.stream().noneMatch(UnitType::canJoinGarrison)) {
            throw new IllegalArgumentException("Замок должен производить хотя бы одного воина для гарнизона");
        }
        products = products.stream().sorted(Comparator.comparingInt(UnitType::battleOrder)).toList();
    }

    /**
     * Выбирает спутника первого рыцаря из доступных защитников замка.
     *
     * @return сильнейший тип, при равенстве силы последний по порядку строя
     */
    public UnitType startingCompanion() {
        return products.stream()
                .filter(UnitType::canJoinGarrison)
                .max(Comparator.comparingInt(UnitType::strength).thenComparingInt(UnitType::battleOrder))
                .orElseThrow();
    }
}
