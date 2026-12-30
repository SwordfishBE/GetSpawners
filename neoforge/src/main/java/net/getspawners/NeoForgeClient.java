package net.getspawners;

import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@Mod(value = GetSpawnersMod.MOD_ID, dist = Dist.CLIENT)
public final class NeoForgeClient {
    public NeoForgeClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> configScreen(parent));
    }

    private static Screen configScreen(Screen parent) {
        String cloth = ModList.get().getModContainerById("cloth_config")
                .map(mod -> mod.getModInfo().getVersion().toString()).orElse(null);
        if (cloth != null && Platform.compareVersions(cloth, ClothConfigNotice.MINIMUM) >= 0) {
            return GetSpawnersClothConfigScreen.create(parent);
        }
        return ClothConfigNotice.create(parent, cloth);
    }
}
