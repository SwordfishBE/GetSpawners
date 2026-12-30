package net.getspawners;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;

public final class GetSpawnersModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        if (!FabricLoader.getInstance().isModLoaded("cloth-config")) {
            return parent -> ClothConfigNotice.create(parent, null);
        }
        if (!hasCompatibleClothConfig()) {
            String installed = FabricLoader.getInstance().getModContainer("cloth-config").orElseThrow()
                    .getMetadata().getVersion().getFriendlyString();
            return parent -> ClothConfigNotice.create(parent, installed);
        }

        return GetSpawnersClothConfigScreen::create;
    }

    static boolean hasCompatibleClothConfig() {
        var cloth = FabricLoader.getInstance().getModContainer("cloth-config");
        if (cloth.isEmpty()) {
            return false;
        }
        try {
            return VersionPredicate.parse(">=" + ClothConfigNotice.MINIMUM).test(cloth.get().getMetadata().getVersion());
        } catch (VersionParsingException exception) {
            return false;
        }
    }

}
