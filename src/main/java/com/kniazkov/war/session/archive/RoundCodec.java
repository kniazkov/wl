package com.kniazkov.war.session.archive;

import com.kniazkov.war.core.economy.PayrollLoss;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.ReleaseRequest;
import com.kniazkov.war.core.recruitment.KnightOffer;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.ProductionNotice;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.view.MarchStage;
import com.kniazkov.war.core.view.MessageView;
import com.kniazkov.war.core.view.Siege;
import com.kniazkov.war.engine.random.GameRandom;
import com.kniazkov.war.engine.recruitment.RecruitmentPlan;
import com.kniazkov.war.engine.recruitment.RecruitmentState;
import com.kniazkov.war.engine.state.WorldSnapshot;
import com.kniazkov.war.engine.turn.FrontHistory;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.engine.turn.MarchHistory;
import com.kniazkov.war.engine.turn.PendingPickups;
import com.kniazkov.war.engine.turn.RoundMessages;
import java.io.IOException;
import java.util.Comparator;
import java.util.Optional;
import java.util.OptionalInt;

/** Место продолжения раунда. Награду для незакрытого окна находим по клетке в исходной карте. */
record RoundCodec(MapData data) {
    void write(SaveOutput out, GameSnapshot game) throws IOException {
        out.writeLong(game.random().combat());
        out.writeLong(game.random().recruitment());
        out.writeLong(game.random().desertion());
        out.sides(game.recruitment(), state -> {
            out.writeInt(state.lastOfferRound().orElse(0));
            out.writeInt(state.nextOfferRound());
            out.optional(state.pendingOffer(), offer -> writeOffer(out, offer));
        });
        out.sides(game.pendingPickups().bySide(), cells -> out.list(cells, out::cell));
        out.list(game.pendingPickups().resume(), out::writeLong);
        out.optional(game.pendingCastle(), out::cell);
        var messages = game.messages();
        out.list(messages.production(), notice -> {
            out.code(notice.kind());
            out.code(notice.request().side());
            out.cell(notice.request().castle());
            out.type(notice.request().type());
        });
        out.list(messages.losses(), loss -> {
            out.id(loss.id());
            out.type(loss.type());
            out.code(loss.cause());
        });
        out.optional(messages.recruitment(), plan -> {
            out.cell(plan.castle());
            writeOffer(out, plan.offer());
            out.list(plan.destinations(), out::cell);
        });
        out.optional(messages.reward(), reward -> {
            out.cell(reward.site());
            out.writeInt(reward.joined());
        });
        writeHistory(out, game);
        HabitCodec.write(out, game.habits());
        StrengthCodec.write(out, game.strengths());
    }

    private static void writeHistory(SaveOutput out, GameSnapshot game) throws IOException {
        out.sides(game.fronts().bySide(), sites -> out.map(sites, Cell.ROW_ORDER, out::cell, siege -> {
            out.writeInt(siege.began());
            out.writeInt(siege.seen());
            out.writeInt(siege.repulses());
        }));
        out.sides(game.marches().bySide(), groups -> out.map(groups, Comparator.naturalOrder(), out::writeLong,
                stage -> writeStage(out, stage)));
    }

    GameSnapshot read(SaveInput in, WorldSnapshot world, TurnState turn, Optional<Side> human, int format)
            throws IOException {
        var random = new GameRandom(in.readLong(), in.readLong(), in.readLong());
        var recruitment = in.sides(() -> {
            int last = in.readInt();
            return new RecruitmentState(last == 0 ? OptionalInt.empty() : OptionalInt.of(last),
                    in.readInt(), in.optional(() -> readOffer(in)));
        });
        var pickups = new PendingPickups(in.sides(() -> in.list(SaveInput.CELLS, in::cell)),
                in.list(SaveInput.UNITS, in::readLong));
        var castle = in.optional(in::cell);
        var notices = in.list(data.castles().size(), () -> new ProductionNotice(in.code(ProductionNotice.Kind.class),
                new ReleaseRequest(in.code(Side.class), in.cell(), in.type(data.rules()))));
        var losses = in.list(SaveInput.UNITS,
                () -> new PayrollLoss(in.id(), in.type(data.rules()), in.code(PayrollLoss.Cause.class)));
        var plan = in.optional(() -> new RecruitmentPlan(in.cell(), readOffer(in),
                in.list(KnightOffer.MAX_COMPANIONS + 1, in::cell)));
        var reward = in.optional(() -> {
            var site = in.cell();
            return new MessageView.Reward(site, world.ruins().at(site).reward(), in.readInt());
        });
        var messages = new RoundMessages(notices, losses, plan, reward);
        var fronts = format == 1 ? FrontHistory.EMPTY : new FrontHistory(in.sides(() ->
                in.map(data.castles().size(), in::cell, () -> new Siege(in.readInt(), in.readInt(), in.readInt()))));
        var marches = format < 3 ? MarchHistory.EMPTY : new MarchHistory(in.sides(() ->
                in.map(SaveInput.UNITS, in::readLong, () -> readStage(in))));
        var habits = HabitCodec.read(in, format);
        return new GameSnapshot(world, turn, human, messages, random, recruitment, pickups, castle, fronts, marches,
                habits, StrengthCodec.read(in, format));
    }

    private static void writeStage(SaveOutput out, MarchStage stage) throws IOException {
        out.writeInt(stage.began());
        out.writeInt(stage.deadline());
        out.list(stage.legs(), leg -> {
            out.cell(leg.origin());
            out.cell(leg.target());
        });
    }

    private static MarchStage readStage(SaveInput in) throws IOException {
        return new MarchStage(in.readInt(), in.readInt(),
                in.list(MarchStage.LIMIT, () -> new MarchStage.Leg(in.cell(), in.cell())));
    }

    private static void writeOffer(SaveOutput out, KnightOffer offer) throws IOException {
        out.writeInt(offer.price());
        out.list(offer.companions(), out::type);
    }

    private KnightOffer readOffer(SaveInput in) throws IOException {
        return new KnightOffer(in.readInt(), in.list(KnightOffer.MAX_COMPANIONS, () -> in.type(data.rules())));
    }
}
