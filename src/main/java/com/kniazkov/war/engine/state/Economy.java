package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.economy.Budget;
import com.kniazkov.war.core.economy.SideEconomy;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import java.util.List;
import java.util.Objects;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;

/**
 * Расчёты ядра для одной позиции. Прогноз не меняет ни казну, ни заказы.
 * На карту и в анализатор передают только сведения собственной стороны.
 */
public final class Economy {
    private final WorldState state;
    private final WorldSnapshot snapshot;

    Economy(WorldState state) {
        this.state = state;
        snapshot = state.snapshot();
    }

    /**
     * Находит текущий остаток и состояние блокировки заказов.
     *
     * @param side сторона партии
     * @return сохранённые данные стороны
     * @throws IllegalArgumentException если сторона отсутствует в позиции
     */
    public SideEconomy of(Side side) {
        return Accounts.require(snapshot, side);
    }

    /**
     * Считает фактические доходы и расходы по замкам и уже размещённым воинам.
     *
     * @param side сторона партии
     * @return суммы для расчёта жалования без будущих выпусков
     * @throws IllegalArgumentException если сторона отсутствует в позиции
     */
    public Budget current(Side side) {
        of(side);
        long taxes = snapshot.deployment().castlesOf(side).stream()
                .mapToLong(cell -> snapshot.deployment().castle(cell).spec().tax()).sum();
        long salaries = army(side).mapToLong(unit -> unit.type().salary()).sum();
        return new Budget(taxes, salaries);
    }

    /**
     * Добавляет жалование только за успешные выпуски своей стороны при ближайшем переходе.
     *
     * @param side сторона партии
     * @param round текущий раунд, в конце которого продвинутся заказы
     * @return прогноз на следующую выплату
     * @throws IllegalArgumentException если сторона отсутствует или раунд недопустим
     */
    public Budget forecast(Side side, int round) {
        Budget budget = current(side);
        long extra = state.castles().forecast(side, round).stream()
                .filter(release -> !release.blocked())
                .mapToLong(release -> release.request().type().salary()).sum();
        return new Budget(budget.taxes(), budget.salaries() + extra);
    }

    /**
     * Записывает фактическое поступление, например золото из руин.
     *
     * @param side получатель
     * @param amount полученное золото
     * @return позиция после зачисления
     * @throws IllegalArgumentException если сторона отсутствует или сумма отрицательна
     * @throws ArithmeticException если остаток не помещается в long
     */
    public WorldState credit(Side side, long amount) {
        return update(side, of(side).credited(amount));
    }

    /**
     * Оплачивает покупку из казны стороны.
     *
     * @param side плательщик
     * @param amount цена покупки
     * @return позиция после списания
     * @throws IllegalArgumentException если сторона отсутствует или стоимость отрицательна
     * @throws IllegalStateException если на покупку не хватает золота
     */
    public WorldState spend(Side side, long amount) {
        return update(side, of(side).spent(amount));
    }

    /**
     * Проверяет право снова давать заказы после завершённого действия. У заблокированной стороны
     * нет действующих заказов, поэтому в прогнозе нет прибавки за будущие выпуски.
     *
     * @param side сторона партии
     * @return позиция с учётом первого профицита после дезертирства
     * @throws IllegalArgumentException если сторона отсутствует
     */
    public WorldState review(Side side) {
        var previous = of(side);
        if (!previous.productionBlocked()) {
            return state;
        }
        var reviewed = previous.review(current(side));
        return previous.equals(reviewed) ? state : update(side, reviewed);
    }

    /**
     * Собирает налог и выплачивает жалование после фактического выпуска. Исполнитель раунда
     * вызывает этот переход один раз для стороны и передаёт отдельный источник случайных чисел.
     *
     * @param side сторона партии
     * @param random источник для выбора дезертиров среди воинов одного типа
     * @return итоговая позиция и потери этой выплаты
     * @throws IllegalArgumentException если сторона отсутствует
     * @throws ArithmeticException если итоговый остаток не помещается в long
     */
    public PayrollResult settle(Side side, RandomGenerator random) {
        Objects.requireNonNull(random, "random");
        Budget budget = current(side);
        long gold = of(side).gold();
        if (budget.shortfall(gold)) {
            return new Desertion(state, side, random).resolve(-budget.balance() - gold);
        }
        var previous = of(side);
        var account = previous.paid(budget);
        WorldState paid = account.equals(previous) ? state : update(side, account);
        return new PayrollResult(paid, List.of());
    }

    Stream<Unit> army(Side side) {
        Deployment deployment = snapshot.deployment();
        return deployment.stacksOf(side).stream()
                .flatMap(cell -> deployment.at(cell).orElseThrow().members().stream())
                .map(id -> snapshot.units().find(id).orElseThrow());
    }

    WorldState update(Side side, SideEconomy next) {
        return state.withSnapshot(snapshot.withEconomies(Accounts.replace(snapshot.economies(), side, next)));
    }
}
