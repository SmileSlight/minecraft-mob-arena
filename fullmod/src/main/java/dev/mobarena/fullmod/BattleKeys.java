package dev.mobarena.fullmod;

/** Shared action bindings and labels for the overhead battle controls. */
public final class BattleKeys {
    private static final String SKILL_KEYS = "1234";
    private static final String CLASSIC_SKILLS = "QWER";
    private static final String CLASSIC_SUMMONERS = "DF";
    private static final String CLASSIC_EQUIPMENT = "123456";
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
    public static int skillSlot(int key, boolean classic) {
        int index = (classic ? CLASSIC_SKILLS : SKILL_KEYS).indexOf(key);
        return index < 0 ? 0 : index + 2;
    }

    public static int summonerSlot(int key, boolean classic) {
        return (classic ? CLASSIC_SUMMONERS : SUMMONER_KEYS).indexOf(key) + 1;
    }

    public static int equipmentSlot(int key, boolean classic) {
        return (classic ? CLASSIC_EQUIPMENT : EQUIPMENT_KEYS).indexOf(key) + 1;
    }

    public static boolean actionKey(int key, boolean classic) {
        return skillSlot(key, classic) != 0 || summonerSlot(key, classic) != 0 || equipmentSlot(key, classic) != 0;
    }

    public static String skillLabel(int slot, boolean classic) {
        return String.valueOf((classic ? CLASSIC_SKILLS : SKILL_KEYS).charAt(slot - 2));
    }

    public static String summonerLabel(int index, boolean classic) {
        return String.valueOf((classic ? CLASSIC_SUMMONERS : SUMMONER_KEYS).charAt(index));
    }

    public static String equipmentLabel(int index, boolean classic) {
        return String.valueOf((classic ? CLASSIC_EQUIPMENT : EQUIPMENT_KEYS).charAt(index));
    }

    public static int inventoryKey(boolean detailed) {
        return detailed ? 'M' : 'C';
    }

    public static String inventoryLabel(boolean detailed) {
        return String.valueOf((char) inventoryKey(detailed));
    }
}
