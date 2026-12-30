package net.getspawners;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.Properties;

final class ClothConfigNotice {
    static final String MINIMUM = loadMinimum();

    private ClothConfigNotice() {
    }

    private static String loadMinimum() {
        try (var stream = ClothConfigNotice.class.getResourceAsStream("/getspawners-cloth.properties")) {
            if (stream == null) {
                return "26.4";
            }
            var properties = new Properties();
            properties.load(stream);
            return properties.getProperty("minimum", "26.4");
        } catch (IOException exception) {
            GetSpawnersMod.LOGGER.warn("Could not read the Cloth Config compatibility setting.", exception);
            return "26.4";
        }
    }

    static Screen create(Screen parent, String installedVersion) {
        String requirement = installedVersion == null
                ? "Install a compatible version of Cloth Config to edit the configuration here."
                : "This screen requires Cloth Config " + MINIMUM + " or newer. Installed: " + installedVersion + ".";
        return new AlertScreen(() -> Minecraft.getInstance().setScreenAndShow(parent),
                Component.literal(GetSpawnersMod.MOD_NAME),
                Component.literal(requirement + " You can also edit config/getspawners.json and use /gs reload."));
    }
}
