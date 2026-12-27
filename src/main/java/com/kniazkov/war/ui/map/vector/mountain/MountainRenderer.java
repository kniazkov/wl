package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Graphics2D;
import java.util.Objects;

/** Самостоятельный ограниченный художник горной светотени; не изменяет географию и UI. */
public final class MountainRenderer {
    private final MountainProjector projector;
    private final MountainMasker masker;

    /**
     * Подготавливает производные одного неизменяемого мира без пиксельных буферов.
     * @param terrain исходные горы и фактические дороги
     */
    public MountainRenderer(MountainTerrain terrain) {
        this(new MountainProjector(new MountainField(terrain)), new MountainMasker(terrain));
    }

    MountainRenderer(MountainProjector projector, MountainMasker masker) {
        this.projector = Objects.requireNonNull(projector, "projector");
        this.masker = Objects.requireNonNull(masker, "masker");
    }

    /**
     * План общей логической области изображения с полным запасом всех фаз.
     * @param area рабочая область растеризатора в мировых клетках
     * @return план гор
     */
    public MountainRenderPlan plan(WorldBounds area) {
        return new MountainRenderPlan(new MountainScreePlan(projector.plan(area)));
    }

    /**
     * Консервативное исключение пустого блока, включая соседние вершины и
     * все исходные строки проекции, контуры, контакт и осыпь. Если в запасе
     * нет ни одного конуса, нулевая высота не создаёт склона, уступа или тени.
     * @param plan план гор целого рабочего блока
     * @return возможен ненулевой вклад скал
     */
    public boolean mayDraw(MountainRenderPlan plan) {
        return projector.mayProject(plan.scree().contacts().maskPlan());
    }

    /**
     * Максимум последовательных фаз: исходные высоты/проекция, маска,
     * контакт и один контур, осыпь. Не сумма освобождаемых массивов.
     * Внешний растеризатор добавляет собственные буферы; соседняя фаза холмов
     * с этим резервом не складывается, если её результат уже освобождён.
     * @param plan рабочая область
     * @return консервативные рабочие байты гор без буфера изображения
     */
    public long scratchBytes(MountainRenderPlan plan) {
        var source = plan.scree().contacts().maskPlan();
        return Math.max(Math.max(projector.scratchBytes(source), MountainMasker.scratchBytes(source)),
                Math.max(plan.contourPhaseBytes(), plan.scree().scratchBytes()));
    }

    /**
     * Рисует 24 исходных слоя, затем осыпь. Исходная проекция освобождается
     * до создания контакта, ни один пиксельный буфер мира здесь не выделяется.
     * @param pen установленное мировое перо
     * @param plan рабочая область
     */
    public void draw(Graphics2D pen, MountainRenderPlan plan) {
        var fields = prepare(plan);
        MountainContours.draw(pen, plan, fields.mask(), fields.contact());
        masker.scree().draw(pen, plan.scree(), fields.mask(), fields.contact());
    }

    Fields prepare(MountainRenderPlan plan) {
        MountainRandom.checkpoint();
        var contactPlan = plan.scree().contacts();
        // Маска не удерживает проекцию, контакт не удерживает маску; лишь эти
        // две выходные сетки нужны одновременно для всех контуров и осыпи.
        var mask = masker.mask(projector.project(contactPlan.maskPlan()));
        return new Fields(mask, masker.contacts().contact(contactPlan, mask));
    }

    record Fields(MountainMask mask, MountainContactField contact) {
    }
}
