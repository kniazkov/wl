package com.kniazkov.war.ai.series;

import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.ai.strike.StrikeBranch;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.stream.Collectors;

/** Устойчивый к порядку коллекций отпечаток конкретных условных действий и их исходов. */
final class SeriesSignature {
    private final IdentityHashMap<SeriesNode, String> cache = new IdentityHashMap<>();

    String signature(SeriesNode node) {
        var existing = cache.get(node);
        if (existing != null) {
            return existing;
        }
        // Причина отмены не меняет совершённых действий и последствий, если дальше уже ничего не происходит.
        var text = node instanceof SeriesNode.Attack attack ? attack(attack) : "stop";
        var result = digest(text);
        cache.put(node, result);
        return result;
    }

    private String attack(SeriesNode.Attack node) {
        var edges = node.edges().stream().map(edge -> condition(edge.outcome()) + ">" + signature(edge.next()))
                .sorted().collect(Collectors.joining(";"));
        return node.strike().proposal().key() + "|" + edges;
    }

    private static String condition(StrikeBranch branch) {
        var result = branch.battle();
        var survivors = result.survivors().stream().map(item -> unit(item.unit(),
                        branch.position().roster().reference(item.unit().id()).orElseThrow()) + "@" + cell(item.cell()))
                .collect(Collectors.joining(";"));
        var lost = branch.lost().stream().sorted(FighterRef.ORDER).map(SeriesSignature::ref)
                .collect(Collectors.joining(";"));
        var casualties = result.casualties().stream().map(item -> unit(item.unit(),
                        branch.position().roster().reference(item.unit().id()).orElseThrow()) + "@" + cell(item.cell()))
                .sorted().collect(Collectors.joining(";"));
        return branch.value().probability().toPlainString() + "|" + result.victory() + "|"
                + result.owner().map(Object::toString).orElse("-") + "|" + result.walls().orElse(-1)
                + "|" + survivors + "|" + lost + "|" + casualties + "|"
                + branch.position().sites().readers().stream().sorted().toList();
    }

    private static String unit(Unit unit, FighterRef ref) {
        var temples = unit.temples().stream().sorted(Cell.ROW_ORDER).map(SeriesSignature::cell)
                .collect(Collectors.joining(";"));
        return ref(ref) + ":" + unit.remainingMovement() + ":" + temples + ":" + unit.bonuses();
    }

    private static String ref(FighterRef ref) {
        return switch (ref) {
            case FighterRef.Own own -> "own:" + own.id().value();
            case FighterRef.Visible seen -> "visible:" + cell(seen.cell()) + ":" + seen.slot()
                    + ":" + seen.type().code();
        };
    }

    private static String cell(Cell cell) {
        return cell.x() + "," + cell.y();
    }

    private static String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 отсутствует", ex);
        }
    }
}
