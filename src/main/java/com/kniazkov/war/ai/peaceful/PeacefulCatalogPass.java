package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.ai.offense.OffensiveCatalogPass;
import com.kniazkov.war.ai.offense.OffensiveGroups;
import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.core.map.Cell;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Структурный небоевой каталог P14, без вычисления вероятности или маршрута. */
public enum PeacefulCatalogPass implements Pass<PeacefulCatalogQuery, PeacefulCatalog> {
    /** Независимый перебор по текущей условной ветви. */
    INSTANCE;

    @Override
    public PeacefulCatalog analyze(PeacefulCatalogQuery query) {
        var position = query.position();
        var sites = new PeacefulSites(query);
        var support = new StructuralSupport(position);
        var catalog = OffensiveCatalogPass.INSTANCE.analyze(position);
        var stacks = catalog.stacks().stream().map(stack -> stack(sites, support, stack,
                query.ordinaryPerOrigin())).toList();
        return new PeacefulCatalog(stacks, sites.mandatory);
    }

    private static PeacefulStack stack(PeacefulSites sites, StructuralSupport support, OffensiveGroups stack,
                                       int quota) {
        var origin = stack.origin();
        var groups = stack.groups().stream().filter(support::canLeave).toList();
        var targets = targets(sites, origin);
        var chosen = new ArrayList<PeacefulTarget>();
        int ordinary = 0;
        int omitted = 0;
        for (var target : targets) {
            if (target.mandatory()) {
                chosen.add(target);
            } else if (ordinary == quota) {
                // Не проверенные цели остаются пропусками, даже если позднее окажутся недопустимыми.
                omitted++;
            } else if (groups.stream().anyMatch(group -> support.accepts(group, target.cell()))) {
                chosen.add(target);
                ordinary++;
            }
        }
        return new PeacefulStack(origin, groups, stack.omitted(), chosen, omitted);
    }

    private static List<PeacefulTarget> targets(PeacefulSites sites, Cell origin) {
        var cells = new HashSet<>(sites.castles);
        cells.addAll(sites.friendly);
        cells.addAll(sites.defense);
        var adjacent = adjacent(sites, origin);
        cells.addAll(adjacent);
        cells.addAll(sites.advances.getOrDefault(origin, Set.of()));
        cells.remove(origin);
        return cells.stream().filter(cell -> sites.mandatory.contains(cell) || sites.available(cell))
                .map(cell -> target(sites, origin, cell, adjacent.contains(cell)))
                .sorted(Comparator.comparing(PeacefulTarget::mandatory).reversed()
                        .thenComparingInt(target -> priority(target))
                        .thenComparingInt(target -> distance(origin, target.cell()))
                        .thenComparing(PeacefulTarget::cell, Cell.ROW_ORDER)).toList();
    }

    private static Set<Cell> adjacent(PeacefulSites sites, Cell origin) {
        var result = new HashSet<Cell>();
        sites.position.board().neighbors(origin).forEach(cell -> result.add(sites.position.site(cell)));
        return Set.copyOf(result);
    }

    private static PeacefulTarget target(PeacefulSites sites, Cell origin, Cell cell, boolean adjacent) {
        var reasons = EnumSet.noneOf(PeacefulReason.class);
        var threat = sites.threat(cell);
        if (sites.castles.contains(cell) || sites.friendly.contains(cell)) {
            reasons.add(PeacefulReason.REINFORCE);
        }
        if (sites.defense.contains(cell) || threat != PeacefulTarget.Threat.NONE) {
            reasons.add(PeacefulReason.DEFEND);
        }
        if (retreat(sites, origin, cell, adjacent)) {
            reasons.add(PeacefulReason.RETREAT);
        }
        if (adjacent) {
            reasons.add(PeacefulReason.MARCH);
        }
        if (advance(sites, origin, cell, adjacent)) {
            reasons.add(PeacefulReason.ADVANCE);
        }
        return new PeacefulTarget(cell, reasons, sites.mandatory.contains(cell), threat);
    }

    private static boolean retreat(PeacefulSites sites, Cell origin, Cell cell, boolean adjacent) {
        return sites.threat(origin) != PeacefulTarget.Threat.NONE && sites.threat(cell) == PeacefulTarget.Threat.NONE
                && (sites.castles.contains(cell) || adjacent || sites.friendly.contains(cell));
    }

    private static boolean advance(PeacefulSites sites, Cell origin, Cell cell, boolean adjacent) {
        return sites.advances.getOrDefault(origin, Set.of()).contains(cell) || adjacent
                && sites.hostile.stream().anyMatch(enemy -> distance(cell, enemy) < distance(origin, enemy));
    }

    private static int priority(PeacefulTarget target) {
        return target.reasons().stream().mapToInt(PeacefulReason::ordinal).min().orElse(Integer.MAX_VALUE);
    }

    private static int distance(Cell first, Cell second) {
        // Только порядок перебора, не цена пути P03.
        return Math.max(Math.abs(first.x() - second.x()), Math.abs(first.y() - second.y()));
    }
}
