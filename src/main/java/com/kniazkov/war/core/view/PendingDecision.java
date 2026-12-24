package com.kniazkov.war.core.view;

/**
 * Обязательное окно действия или сообщение партии, которое нужно закрыть.
 * Сеанс передаёт его только стороне, от которой игра ждёт ответа.
 */
public sealed interface PendingDecision permits PickupView, RecruitmentView, CastleProductionView, MessageView {
}
