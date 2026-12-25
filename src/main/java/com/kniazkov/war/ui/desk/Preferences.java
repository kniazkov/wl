package com.kniazkov.war.ui.desk;

/**
 * Настройки рабочего стола. Нулевой масштаб означает выбор по плотности экрана.
 * @param language язык
 * @param fullscreen полноэкранный режим
 * @param scale масштаб в процентах
 */
public record Preferences(String language, boolean fullscreen, int scale) {
    /** Первое включение и восстановление повреждённых настроек. */
    public static final Preferences DEFAULT = new Preferences("ru", false, 0);

    /** Проверяет в том числе язык из файла предыдущей версии приложения. */
    public Preferences {
        if (!Words.languages().contains(language) || scale != 0 && (scale < 100 || scale > 200 || scale % 25 != 0)) {
            throw new IllegalArgumentException("Недопустимые настройки экрана");
        }
    }

    /**
     * Учитывает системное масштабирование лишь один раз.
     * @param system коэффициент операционной системы
     * @param limit наибольший доступный процент
     * @return физический масштаб в процентах
     */
    public int effective(double system, int limit) {
        int automatic = (int) Math.ceil(system * 4 - 0.5) * 25;
        return Math.clamp(scale == 0 ? automatic : scale, 100, limit);
    }

    /**
     * Определяет допустимые размеры элементов для рабочей области.
     * @param width ширина в физических пикселях
     * @param height высота в физических пикселях
     * @return максимальный процент
     */
    public static int limit(int width, int height) {
        return Math.clamp(Math.min(width / 288, height / 150), 4, 8) * 25;
    }
}
