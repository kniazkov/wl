package com.kniazkov.war.core.view;

/**
 * Текущее обязательное окно подбора, найма или управления захваченным замком.
 * Сеанс передаёт его только стороне, от которой игра ждёт ответа.
 */
public sealed interface PendingDecision permits PickupView, RecruitmentView, CastleProductionView {
}
