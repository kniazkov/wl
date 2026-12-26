package com.kniazkov.war.ai.economy;

/** Диспетчер завершённых действий и проверка общей блокировки только после действия. */
final class CalendarActions {
    private CalendarActions() {
    }

    static CashFlow apply(CalendarWorld world, CalendarEvent event) {
        var actor = event.moment().actor();
        var action = event.action();
        if (actor != world.side && financial(action)) {
            throw new IllegalArgumentException("В календаре одна казна");
        }
        if (event.moment().phase() == CalendarMoment.Phase.RECRUITMENT
                && !(action instanceof CalendarAction.Hire || action instanceof CalendarAction.Expense)) {
            throw new IllegalArgumentException("Действие недоступно на этапе найма");
        }
        var flow = switch (action) {
            case CalendarAction.Order order -> CalendarOrders.order(world, order);
            case CalendarAction.Expense expense -> expense(world, expense.gold());
            case CalendarAction.Receipt receipt -> receipt(world, receipt);
            case CalendarAction.Hire hire -> CalendarOrders.hire(world, event, hire);
            case CalendarAction.Loot loot -> CalendarLoot.apply(world, event, loot);
            case CalendarAction.Dismiss dismiss -> CalendarMovement.dismiss(world, actor, dismiss);
            case CalendarAction.Move move -> CalendarMovement.move(world, actor, move);
            case CalendarAction.Battle battle -> CalendarBattle.apply(world, battle);
            case CalendarAction.Losses losses -> CalendarBattle.losses(world, losses);
            case CalendarAction.Capture capture -> CalendarBattle.capture(world, capture.castle(), actor);
        };
        world.review();
        return flow;
    }

    private static boolean financial(CalendarAction action) {
        return action instanceof CalendarAction.Order || action instanceof CalendarAction.Expense
                || action instanceof CalendarAction.Receipt || action instanceof CalendarAction.Hire
                || action instanceof CalendarAction.Loot;
    }

    private static CashFlow expense(CalendarWorld world, long gold) {
        world.account = world.account.spent(gold);
        return new CashFlow(0, 0, gold, 0);
    }

    private static CashFlow receipt(CalendarWorld world, CalendarAction.Receipt receipt) {
        world.account = world.account.credited(receipt.gold());
        return receipt.contingent() ? new CashFlow(0, receipt.gold(), 0, 0)
                : new CashFlow(receipt.gold(), 0, 0, 0);
    }
}
