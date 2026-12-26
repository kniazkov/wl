package com.kniazkov.war.ai.projection;

import com.kniazkov.war.ai.assets.AssetValue;
import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.ai.strength.ArmyStrengthPass;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.view.strength.SideScore;
import java.util.List;
import java.util.Optional;

/** P12 для модели P14: прежние P07/P08 и D/H, только по допустимым условным сведениям. */
public enum PresumedStrengthPass implements Pass<PresumedPosition, PresumedStrength> {
    /** Пересчитывает оценку на данной расстановке без чтения скрытого мира. */
    INSTANCE;

    @Override
    public PresumedStrength analyze(PresumedPosition position) {
        var actor = position.actor();
        if (!position.active().contains(actor)) {
            return new PresumedStrength(actor, position.round(), SideScore.ZERO, Optional.empty());
        }
        // P12 измеряет потенциал полного хода. P07 восстанавливает лишь локальный запас
        // для расчёта срока; реальные остатки условной ветви при этом не переписываются.
        var army = ArmyStrengthPass.INSTANCE.fromPerspective(position.inspection(),
                id -> position.roster().reference(id).orElseThrow());
        var score = new SideScore(army.overall().offensive(), castles(position), knights(position));
        return new PresumedStrength(actor, position.round(), score, Optional.of(army));
    }

    private static double castles(PresumedPosition position) {
        return position.castles().keySet().stream().sorted(Cell.ROW_ORDER).map(position.castles()::get)
                .filter(town -> town.owner() == position.actor())
                .mapToDouble(town -> AssetValue.castle(town.estimatedTax(), town.walls(), town.products()))
                .reduce(0.0, Double::sum);
    }

    private static int knights(PresumedPosition position) {
        return position.roster().stacks().values().stream().flatMap(List::stream).map(PresumedFighter::model)
                .filter(unit -> unit.owner() == position.actor())
                .mapToInt(unit -> AssetValue.knight(unit.type(), unit.bonusValue())).sum();
    }
}
