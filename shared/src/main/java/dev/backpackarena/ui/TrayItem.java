package dev.backpackarena.ui;

/** Маркер экземпляра в хранилище. Координаты отсчитываются от левого верхнего слота рюкзака. */
public record TrayItem(int id, int sourceSlot, long dropTick) {
    public static final String TAB = "STORAGE_TRAY";
    private static final String PREFIX = "ba.tray/";

    public String marker() {
        return PREFIX + id + "/" + sourceSlot + "/" + dropTick;
    }

    public static TrayItem read(String marker) {
        if (marker == null || !marker.startsWith(PREFIX)) return null;
        String[] fields = marker.substring(PREFIX.length()).split("/", -1);
        if (fields.length != 3) return null;
        try {
            int slot = Integer.parseInt(fields[1]);
            if (slot < -1 || slot >= 54) return null;
            return new TrayItem(Integer.parseInt(fields[0]), slot, Long.parseLong(fields[2]));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
