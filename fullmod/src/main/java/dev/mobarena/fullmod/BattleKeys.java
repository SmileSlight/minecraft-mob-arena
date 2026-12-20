package dev.mobarena.fullmod;

/** Shared action bindings and labels for the overhead battle controls. */
public final class BattleKeys {
    private static final String SUMMONER_KEYS = "QE";
    private static final String EQUIPMENT_KEYS = "RTFGVB";

    private BattleKeys() {}

    /** An equipment key can select a point, a nearby ally or a heading. Other actives never need a cursor. */
    public enum GearAim { NONE, AREA, ALLY, DIRECTION }

    public static GearAim gearAim(String id) {
        return switch (id) {
            case "redemption" -> GearAim.AREA;
            case "mikael", "vow" -> GearAim.ALLY;
            case "rocketbelt" -> GearAim.DIRECTION;
            default -> GearAim.NONE;
        };
    }

    // GLFW alphanumeric key codes are the corresponding uppercase ASCII values.
    public static int skillSlot(int key) {
        return key >= '1' && key <= '4' ? key - '1' + 2 : 0;
    }

    public static int summonerSlot(int key) {
        return SUMMONER_KEYS.indexOf(key) + 1;
    }

    public static int equipmentSlot(int key) {
        return EQUIPMENT_KEYS.indexOf(key) + 1;
    }

    public static int skillNumber(int slot, boolean overhead) {
        return overhead ? slot - 1 : slot;
    }

    public static String summonerLabel(int index, boolean overhead) {
        return String.valueOf((overhead ? SUMMONER_KEYS : "DF").charAt(index));
    }

    public static String equipmentLabel(int index) {
        return String.valueOf(EQUIPMENT_KEYS.charAt(index));
    }

    public static int inventoryKey(boolean detailed) {
        return detailed ? 'M' : 'C';
    }

    public static String inventoryLabel(boolean detailed) {
        return String.valueOf((char) inventoryKey(detailed));
    }
}
