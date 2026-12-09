package com.wemmbudweller.entity;

/** High-level behaviour states of the Wemmbu Dweller. The id is synced to clients. */
public enum DwellerState {
    STALKING(0), HIDING(1), WATCHING(2), PERIPHERAL(3), VANISHED(4), HUNTING(5);

    private final int id;

    DwellerState(int id) { this.id = id; }

    public int id() { return id; }

    public static DwellerState byId(int id) {
        for (DwellerState s : values()) if (s.id == id) return s;
        return STALKING;
    }
}
