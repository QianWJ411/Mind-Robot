package com.github.qianwj.mindrobot;

import java.io.File;

import net.minecraftforge.common.config.Configuration;

public class Config {

    private static final String[] DEFAULT_WHEEL = { "connection", "night_vision", "settings", "status" };
    private static String[] helmetWheel = DEFAULT_WHEEL;

    public static void synchronizeConfiguration(File configFile) {
        Configuration configuration = new Configuration(configFile);

        helmetWheel = configuration.getStringList(
            "actions",
            "helmet_wheel",
            DEFAULT_WHEEL,
            "Client wheel actions clockwise from the top. Supported: connection, night_vision, settings, status. "
                + "Connection is always available. Settings are shown while idle and status while driving.");

        if (configuration.hasChanged()) {
            configuration.save();
        }
    }

    public static String[] helmetWheel() {
        return helmetWheel.clone();
    }
}
