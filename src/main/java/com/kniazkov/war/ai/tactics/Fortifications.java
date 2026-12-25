package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.map.Cell;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** После срочных боевых приказов проверяет помощь из тыла и расходы на оборону всей стороны. */
final class Fortifications {
    private final Position position;
    private final Campaign campaign;
    private final Threats threats;
    private final FinalRoutes exact;

    Fortifications(Position position, Campaign campaign) {
        this.position = position;
        this.campaign = campaign;
        threats = new Threats(position, true);
        exact = new FinalRoutes(position);
    }

    Optional<Tactics.Action> next(List<Proposal> plans) {
        var purchases = new Construction(campaign);
        Proposal best = null;
        for (var site : position.view.ownCastleCells()) {
            var strikes = threats.at(site);
            if (!strikes.isEmpty()) {
                var fort = new Stronghold(position, campaign, position.town(site), strikes);
                purchases.consider(site, fort.offers());
                best = reinforce(plans, fort, site, best);
            }
        }
        if (best != null) {
            var group = best.group();
            return Optional.of(new Tactics.Action(group.command(best.target()), group.ids(), Optional.empty()));
        }
        return purchases.first().map(site ->
                new Tactics.Action(new CastleCommand.Upgrade(site), Set.of(), Optional.empty()));
    }

    private Proposal reinforce(List<Proposal> plans, Stronghold fort, Cell site, Proposal best) {
        var choice = best;
        for (var order : plans) {
            if (site.equals(order.target()) && threats.at(order.group().origin()).isEmpty()) {
                double gain = fort.relief(order.group());
                var help = new Proposal(order.group(), site, gain, 1, order.distance());
                if (help.profitable() && (choice == null || Proposal.ORDER.compare(help, choice) < 0)) {
                    choice = exact.refine(help).orElse(choice);
                }
            }
        }
        return choice;
    }
}
