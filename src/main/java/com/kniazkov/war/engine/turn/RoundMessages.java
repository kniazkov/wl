package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.economy.PayrollLoss;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.PlannedRelease;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.ProductionNotice;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.MessageView;
import com.kniazkov.war.engine.recruitment.RecruitmentPlan;
import com.kniazkov.war.engine.state.WorldState;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Оставшиеся сообщения начала раунда. Сводка ждёт окончания расчётов следующих цветов.
 *
 * @param production незакрытые предупреждения, затем сообщения о сорванных заказах
 * @param losses потери человека для одной общей сводки
 * @param reward награда до закрытия окна победителем
 * @param recruitment план, по которому ждём ответа стороны или показываем прибывших
 */
public record RoundMessages(List<ProductionNotice> production, List<PayrollLoss> losses,
                            Optional<RecruitmentPlan> recruitment, Optional<MessageView.Reward> reward) {
    /**
     * Собирает сообщения до выдачи приказов.
     * @param production уведомления о выпуске
     * @param losses сводка потерь
     * @param recruitment данные найма
     */
    public RoundMessages(List<ProductionNotice> production, List<PayrollLoss> losses,
                         Optional<RecruitmentPlan> recruitment) {
        this(production, losses, recruitment, Optional.empty());
    }

    /** Нет обязательных сообщений начала раунда. */
    public static final RoundMessages EMPTY = new RoundMessages(List.of(), List.of());

    /**
     * Собирает сообщения до начала найма.
     * @param production незакрытые сообщения замков
     * @param losses потери при выплате жалования
     */
    public RoundMessages(List<ProductionNotice> production, List<PayrollLoss> losses) {
        this(production, losses, Optional.empty());
    }

    /**
     * Копирует обе очереди и проверяет порядок.
     * @throws IllegalArgumentException если сообщения относятся к разным этапам или нарушен порядок показа
     */
    public RoundMessages {
        production = List.copyOf(production);
        losses = List.copyOf(losses);
        Objects.requireNonNull(recruitment, "recruitment");
        Objects.requireNonNull(reward, "reward");
        if (recruitment.isPresent() && (!production.isEmpty() || !losses.isEmpty())) {
            throw new IllegalArgumentException("До закрытия сообщений о выпуске и потерях наём невозможен");
        }
        if (!production.isEmpty() && !losses.isEmpty()) {
            throw new IllegalArgumentException("До закрытия сообщений замков выплаты ещё не начались");
        }
        boolean failed = false;
        for (ProductionNotice notice : production) {
            if (notice.kind() == ProductionNotice.Kind.FAILURE) {
                failed = true;
            } else if (failed) {
                throw new IllegalArgumentException("Предупреждения должны идти раньше сообщений о срыве");
            }
        }
    }

    static RoundMessages afterProduction(WorldState world, int round, Side human, List<PlannedRelease> results) {
        if (!world.snapshot().deployment().castleOwners().contains(human)) {
            return EMPTY;
        }
        var forecast = world.castles().forecast(human, round);
        var warnings = blocked(forecast, human, ProductionNotice.Kind.WARNING);
        var failures = blocked(results, human, ProductionNotice.Kind.FAILURE);
        return new RoundMessages(Stream.concat(warnings, failures).toList(), List.of());
    }

    private static Stream<ProductionNotice> blocked(List<PlannedRelease> releases, Side human,
                                                   ProductionNotice.Kind kind) {
        return releases.stream()
                .filter(PlannedRelease::blocked)
                .map(PlannedRelease::request)
                .filter(request -> request.side() == human)
                .map(request -> new ProductionNotice(kind, request));
    }

    RoundMessages withoutFirst(ProductionNotice expected) {
        if (!production.getFirst().equals(expected)) {
            throw new IllegalStateException("Ожидается закрытие другого сообщения замка");
        }
        return new RoundMessages(production.subList(1, production.size()), List.of());
    }

    void validate(TurnState turn, Optional<Side> human) {
        if (reward.isPresent() != (turn.phase() == TurnPhase.RUINS_REWARD)) {
            throw new IllegalArgumentException("Награда не соответствует этапу");
        }
        validateNotices(turn, human);
    }

    private void validateNotices(TurnState turn, Optional<Side> human) {
        boolean hiring = turn.phase() == TurnPhase.RECRUITMENT_DECISION
                || turn.phase() == TurnPhase.RECRUITMENT_ARRIVALS;
        if (hiring != recruitment.isPresent()) {
            throw new IllegalArgumentException("План найма не соответствует этапу");
        }
        boolean hasNotices = !production.isEmpty();
        if (hasNotices != (turn.phase() == TurnPhase.PRODUCTION_NOTICE)
                || production.stream().anyMatch(n -> human.filter(n.request().side()::equals).isEmpty())) {
            throw new IllegalArgumentException("Очередь сообщений замков не соответствует этапу или игроку");
        }
        if (!validLosses(turn, human)) {
            throw new IllegalArgumentException("Сводка потерь не соответствует этапу выплаты");
        }
    }

    private boolean validLosses(TurnState turn, Optional<Side> human) {
        return switch (turn.phase()) {
            case DESERTION_NOTICE -> !losses.isEmpty();
            case PAYROLL -> losses.isEmpty()
                    || human.filter(side -> turn.side().orElseThrow().compareTo(side) > 0).isPresent();
            default -> losses.isEmpty();
        };
    }

    void validateContents(WorldState world, Optional<Side> human) {
        reward.ifPresent(message -> {
            if (!world.ruins().taken().contains(message.site())
                    || !world.ruins().at(message.site()).reward().equals(message.reward())) {
                throw new IllegalArgumentException("Награда не соответствует руинам");
            }
        });
        if (!production.isEmpty()) {
            validateCastles(world, human.orElseThrow());
        }
        var lost = new HashSet<UnitId>();
        for (PayrollLoss loss : losses) {
            if (!lost.add(loss.id()) || world.unit(loss.id()).isPresent()
                    || loss.id().compareTo(world.snapshot().nextUnitId()) >= 0) {
                throw new IllegalArgumentException("Неверный номер в сводке потерь " + loss.id());
            }
        }
    }

    private void validateCastles(WorldState world, Side human) {
        var remaining = new HashSet<Cell>(world.snapshot().deployment().castlesOf(human));
        for (ProductionNotice notice : production) {
            var request = notice.request();
            if (!remaining.remove(request.castle())) {
                throw new IllegalArgumentException("Чужой или повторный замок в очереди " + request.castle());
            }
            var castle = world.castles().at(request.castle());
            boolean matches = switch (notice.kind()) {
                case FAILURE -> castle.order().isEmpty();
                case WARNING -> castle.order().filter(order -> order.type() == request.type()).isPresent();
            };
            if (!matches || !castle.spec().products().contains(request.type())) {
                throw new IllegalArgumentException("Сообщение не соответствует заказу замка " + request.castle());
            }
        }
    }
}
