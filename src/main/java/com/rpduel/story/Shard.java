package com.rpduel.story;

/** The five shards of the shattered Heart. */
public enum Shard {
    DEPTHS("depths", 0x4FC3F7),
    FLAME("flame", 0xFF7043),
    SOULS("souls", 0x7FE0D8),
    TIDE("tide", 0x26A69A),
    VOID("void", 0xB565D8);

    public final String id;
    public final int color;

    Shard(String id, int color) {
        this.id = id;
        this.color = color;
    }

    public int bit() {
        return 1 << ordinal();
    }

    public static final int ALL = (1 << values().length) - 1;
}
