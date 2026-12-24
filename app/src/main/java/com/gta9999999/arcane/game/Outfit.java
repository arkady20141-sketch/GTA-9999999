package com.gta9999999.arcane.game;

/**
 * Character outfits / disguises used by the police trait-matching system.
 * Changing outfit at a Tailor Shop (or via cheat "outfit") changes the hero's
 * memorized appearance so patrolling guards no longer recognize them.
 */
public class Outfit {
    public final int id;
    public final String name;
    public final String appearanceTrait;
    public final int cloakColor;
    public final int trimColor;
    public final int hairColor;

    public Outfit(int id, String name, String appearanceTrait, int cloakColor, int trimColor, int hairColor) {
        this.id = id;
        this.name = name;
        this.appearanceTrait = appearanceTrait;
        this.cloakColor = cloakColor;
        this.trimColor = trimColor;
        this.hairColor = hairColor;
    }

    public static final Outfit[] CATALOG = new Outfit[]{
            new Outfit(0, "Багряний плащ", "Чорний капюшон", 0xFFDC2626, 0xFFFFD166, 0xFF1F2937),
            new Outfit(1, "Сапфірова туніка", "Срібне волосся", 0xFF2563EB, 0xFF7DD3FC, 0xFFE2E8F0),
            new Outfit(2, "Смарагдова мантія", "Рудий чуб", 0xFF059669, 0xFFA7F3D0, 0xFFD97706),
            new Outfit(3, "Обсидіанове пальто", "Неонова маска", 0xFF1E293B, 0xFFC084FC, 0xFF67E8F9),
            new Outfit(4, "Золота накидка", "Білий берет", 0xFFD97706, 0xFFFEF08A, 0xFFF8FAFC)
    };

    public static Outfit byId(int id) {
        int idx = Math.floorMod(id, CATALOG.length);
        return CATALOG[idx];
    }

    public static Outfit next(int currentId) {
        return byId(currentId + 1);
    }
}
