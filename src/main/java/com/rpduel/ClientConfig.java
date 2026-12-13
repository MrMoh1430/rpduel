package com.rpduel;

import net.minecraftforge.common.ForgeConfigSpec;

/** config/rpduel-client.toml : the installer writes the server address here. */
public final class ClientConfig {
    private ClientConfig() {}

    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.ConfigValue<String> SERVER_ADDRESS;
    public static final ForgeConfigSpec.ConfigValue<String> SERVER_NAME;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("Qalaa Craft").push("server");
        SERVER_ADDRESS = b.comment("Address of the Qalaa Craft server (host or host:port)").define("address", "localhost");
        SERVER_NAME = b.comment("Name shown in the server list").define("name", "Qalaa Craft");
        b.pop();
        SPEC = b.build();
    }
}
