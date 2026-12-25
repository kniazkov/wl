package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.Siege;
import java.util.Map;

/** Срок начала подготовки удара и прогноз выплат по общим для стороны заказам. */
record Campaign(Map<Cell, Siege> sites, int round, Treasury treasury) {
    static final Campaign EMPTY = new Campaign(Map.of(), 0, Treasury.EMPTY);
    private static final int PATIENCE = 3;
    private static final int MAX_REPULSES = 5;

    Campaign {
        sites = Map.copyOf(sites);
    }

    static Campaign of(PlayerPosition player) {
        return new Campaign(player.sieges(), player.round(), new Treasury(player.inspection()));
    }

    boolean active(Cell site) {
        return due(site, Treasury.HORIZON - 1);
    }

    boolean due(Cell site, int preparation) {
        var contact = sites.get(site);
        return contact != null && (contact.elapsed(round) >= PATIENCE || contact.repulses() >= 2
                || preparation + 1 >= treasury.shortage());
    }

    int age(Cell site) {
        var contact = sites.get(site);
        return contact == null ? 0 : contact.elapsed(round);
    }

    boolean overdue(Cell site) {
        var contact = sites.get(site);
        return contact != null && (contact.elapsed(round) >= PATIENCE || contact.repulses() >= 2);
    }

    boolean stalled(Cell site) {
        var contact = sites.get(site);
        return contact != null && contact.repulses() >= 2 && contact.elapsed(round) >= PATIENCE;
    }

    /** Неизвестные усиления гарнизона с рыцарем проверяем с растущим запасом по защите. */
    int caution(Cell site) {
        var contact = sites.get(site);
        return contact == null ? 0 : 2 * Math.min(MAX_REPULSES, contact.repulses());
    }

    boolean permits(int now, int total) {
        return treasury.permits(round, now, total);
    }
}
