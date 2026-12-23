package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.recruitment.KnightOffer;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.view.RecruitmentView;
import com.kniazkov.war.engine.recruitment.RecruitmentPlan;
import com.kniazkov.war.engine.recruitment.RecruitmentState;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.recruitment.OfferGenerator;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.random.RandomGenerator;

/** Проверка срока и исполнение решения о найме одной стороны в неизменяемой позиции. */
public final class Recruitment {
    private final GameState game;
    private final GameSnapshot snapshot;
    private final TurnState turn;

    Recruitment(GameState game) {
        this.game = game;
        snapshot = game.snapshot();
        turn = snapshot.turn();
    }

    static Map<Side, RecruitmentState> initial(WorldState world, RandomGenerator random) {
        var dates = new EnumMap<Side, RecruitmentState>(Side.class);
        var owners = world.snapshot().deployment().castleOwners();
        for (Side side : Side.values()) {
            if (owners.contains(side)) {
                dates.put(side, RecruitmentState.initial(random));
            }
        }
        return Map.copyOf(dates);
    }

    /**
     * Проверяет срок и фактическую казну после жалования. При нехватке мест сохраняет
     * условия до следующей проверки. Новый срок назначает только вместе с показом.
     * @param side очередная сторона
     * @return партия перед решением о найме или после перехода к следующей стороне
     * @throws IllegalStateException если очередь проверки принадлежит другой стороне или уже прошла
     */
    public GameState check(Side side) {
        game.require(TurnPhase.RECRUITMENT, side);
        RecruitmentState state = snapshot.recruitment().get(side);
        if (turn.round() < state.nextOfferRound()) {
            return advance(game.world());
        }
        var result = snapshot.random().forRecruitment(source -> prepare(side, state, source));
        var checked = result.value();
        var dates = new EnumMap<>(snapshot.recruitment());
        dates.put(side, checked.state());
        var next = checked.plan().isPresent()
                ? TurnState.forSide(turn.round(), TurnPhase.RECRUITMENT_DECISION, side) : following();
        var messages = new RoundMessages(List.of(), List.of(), checked.plan());
        return game.transition(game.world(), next, messages, result.random(), dates);
    }

    private Check prepare(Side side, RecruitmentState state, RandomGenerator random) {
        long gold = game.world().economy().of(side).gold();
        if (gold < KnightOffer.PRICE_STEP) {
            return waiting(state, Optional.empty());
        }
        var offer = state.pendingOffer().filter(saved -> saved.price() <= gold)
                .orElseGet(() -> OfferGenerator.INSTANCE.draw(gold, random));
        var plan = RecruitmentPlan.find(game.world(), side, offer, random);
        if (plan.isEmpty()) {
            return waiting(state, Optional.of(offer));
        }
        return new Check(state.shown(turn.round(), random), plan);
    }

    private static Check waiting(RecruitmentState state, Optional<KnightOffer> pending) {
        var deferred = new RecruitmentState(state.lastOfferRound(), state.nextOfferRound(), pending);
        return new Check(deferred, Optional.empty());
    }

    /**
     * Даёт человеку и ИИ одинаковые сведения до принятия решения.
     * @param observer сторона, для которой готовится представление
     * @return собственное предложение, сообщение о прибытии или пустой результат
     */
    public Optional<RecruitmentView> view(Side observer) {
        if (turn.side().filter(side -> side == observer).isEmpty()) {
            return Optional.empty();
        }
        return snapshot.messages().recruitment().map(this::visible);
    }

    private RecruitmentView visible(RecruitmentPlan plan) {
        if (turn.phase() == TurnPhase.RECRUITMENT_DECISION) {
            return new RecruitmentView.Offer(plan.castle(), plan.offer().price());
        }
        var units = new ArrayList<>(plan.offer().companions());
        units.add(game.world().rules().units().knight());
        return new RecruitmentView.Arrivals(plan.castle(), units);
    }

    /**
     * Списывает плату и размещает всех воинов на проверенных местах одним действием.
     * @param side сторона, принявшая предложение
     * @return для человека партия перед показом прибывших, для ИИ сразу следующий этап
     * @throws IllegalStateException если нет предложения для этой стороны
     */
    public GameState accept(Side side) {
        game.require(TurnPhase.RECRUITMENT_DECISION, side);
        var plan = snapshot.messages().recruitment().orElseThrow();
        WorldState hired = game.world().economy().spend(side, plan.offer().price());
        var types = plan.offer().placementOrder(hired.rules().units());
        for (int index = 0; index < types.size(); index++) {
            hired = hired.troops().add(types.get(index), side, plan.destinations().get(index)).state();
        }
        var pending = snapshot.pendingPickups().afterEvent(hired, plan.destinations().getFirst());
        boolean human = side == snapshot.human();
        var next = human ? TurnState.forSide(turn.round(), TurnPhase.RECRUITMENT_ARRIVALS, side) : following();
        var messages = human ? snapshot.messages() : RoundMessages.EMPTY;
        return game.transition(hired, next, messages, snapshot.random(), snapshot.recruitment(), pending);
    }

    /**
     * Закрывает предложение с сохранением назначенного при показе срока.
     * @param side сторона, отказавшаяся от найма
     * @return партия перед следующей проверкой или первым ходом
     * @throws IllegalStateException если нет предложения для этой стороны
     */
    public GameState decline(Side side) {
        game.require(TurnPhase.RECRUITMENT_DECISION, side);
        return advance(game.world());
    }

    /**
     * Закрывает сообщение человека без повторного списания или размещения.
     * @return партия перед следующей проверкой или первым ходом
     * @throws IllegalStateException если нет сообщения о прибытии
     */
    public GameState closeArrivals() {
        game.require(TurnPhase.RECRUITMENT_ARRIVALS, snapshot.human());
        return advance(game.world());
    }

    private GameState advance(WorldState world) {
        return game.transition(world, following(), RoundMessages.EMPTY, snapshot.random(), snapshot.recruitment());
    }

    private TurnState following() {
        var checked = TurnState.forSide(turn.round(), TurnPhase.RECRUITMENT, turn.side().orElseThrow());
        return new TurnOrder(snapshot.world(), snapshot.human()).next(checked, TurnPhase.ORDERS);
    }

    private record Check(RecruitmentState state, Optional<RecruitmentPlan> plan) {
    }
}
