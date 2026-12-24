package com.gta9999999.arcane.game;

/**
 * All superpowers available in Arcane Vice.
 * Every power costs ZERO mana or energy — only a short visual cooldown prevents spam.
 */
public enum PowerType {
    FIREBALL(
            "Вогняна куля",
            "ВОГН",
            "Вибуховий вогняний снаряд. Гучний і смертельний.",
            0.65f,
            0f,
            0xFFFF6B35,
            true
    ),
    HIGH_JUMP(
            "Високий стрибок",
            "СТРИБ",
            "Потужний стрибок у висоту з ударною хвилею приземлення.",
            1.10f,
            0f,
            0xFF38BDF8,
            true
    ),
    SLEEP(
            "Присипляння",
            "СОН",
            "Тихо присипляє ворогів і водіїв. Ідеально для таємного викрадення.",
            1.80f,
            0f,
            0xFFA78BFA,
            false
    ),
    INVISIBILITY(
            "Невидимість",
            "ТІНЬ",
            "Ховає від свідків і поліції, зриваючи впізнання за прикметами.",
            2.40f,
            7.0f,
            0xFF67E8F9,
            false
    ),
    TELEKINESIS(
            "Телекінез",
            "ТЕЛЕ",
            "Притягує або жбурляє найближче авто. Дозволяє красти машини здалеку.",
            1.80f,
            0f,
            0xFFC084FC,
            false
    ),
    SUPERSPEED(
            "Супершвидкість",
            "ШВИДК",
            "Прискорює героя у 2.3 рази з магічним шлейфом для втечі від варти.",
            2.00f,
            6.0f,
            0xFFFACC15,
            false
    ),
    MIND_CONTROL(
            "Контроль розуму",
            "РОЗУМ",
            "Перетворює ворога або копа на вірного союзника на 10 секунд.",
            2.80f,
            10.0f,
            0xFFF472B6,
            false
    ),
    METEOR_STORM(
            "Метеоритний шторм",
            "МЕТЕО",
            "Обрушує дощ палаючих метеоритів для тотального хаосу в місті.",
            3.50f,
            0f,
            0xFFEF4444,
            false
    );

    public final String displayName;
    public final String shortLabel;
    public final String description;
    public final float cooldownSeconds;
    public final float durationSeconds;
    public final int color;
    public final boolean starter;

    PowerType(String displayName, String shortLabel, String description,
              float cooldownSeconds, float durationSeconds, int color, boolean starter) {
        this.displayName = displayName;
        this.shortLabel = shortLabel;
        this.description = description;
        this.cooldownSeconds = cooldownSeconds;
        this.durationSeconds = durationSeconds;
        this.color = color;
        this.starter = starter;
    }

    /**
     * Explicit design invariant: powers never consume mana or energy.
     */
    public int getManaCost() {
        return 0;
    }
}
