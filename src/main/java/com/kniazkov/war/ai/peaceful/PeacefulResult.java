package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.ai.response.ResponseProposal;
import java.math.BigInteger;
import java.util.List;

/**
 * Ненормированный набор небоевых ответов P14 и все ограничения его построения.
 * @param catalog исходные структурные цели и составы
 * @param targets проверенные и пропущенные ответы для перечисленных целей
 * @param omittedUnlistedTargets верхняя граница комбинаций с не перечисленными целями
 */
public record PeacefulResult(PeacefulCatalog catalog, List<PeacefulTargetReport> targets,
                             BigInteger omittedUnlistedTargets) {
    /** Фиксирует незавершённый перебор отдельно от доступных предложений. */
    public PeacefulResult {
        targets = List.copyOf(targets);
        if (omittedUnlistedTargets.signum() < 0) {
            throw new IllegalArgumentException("Отрицательная граница пропуска");
        }
    }

    /** {@return общая верхняя граница непроверенных комбинаций (OMITTED)} */
    public BigInteger omitted() {
        return targets.stream().map(PeacefulTargetReport::omitted)
                .reduce(omittedUnlistedTargets, BigInteger::add);
    }

    /** {@return уникальные физические ответы, с сохранёнными причинами и исходами} */
    public List<PeacefulAnswer> answers() {
        var canonical = new PeacefulCanonical();
        targets.forEach(target -> target.attempts().forEach(canonical::add));
        return canonical.answers();
    }

    /** {@return канонические ненормированные предложения в устойчивом порядке} */
    public List<ResponseProposal> proposals() {
        return answers().stream().map(PeacefulAnswer::proposal).toList();
    }

    /** {@return дескрипторы предложений для повторной проверки на общей ветви #126} */
    public List<PeacefulAction> actions() {
        return answers().stream().map(PeacefulAnswer::representative).toList();
    }
}
