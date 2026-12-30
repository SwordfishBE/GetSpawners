package net.getspawners;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;

import java.nio.file.Path;

@Mod(GetSpawnersMod.MOD_ID)
public final class Platform {
    public Platform() {
        GetSpawnersMod.initialize();
    }

    static void registerEvents() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((RegisterCommandsEvent event) -> GetSpawnersMod.registerCommands(event.getDispatcher()));
        bus.addListener((BreakBlockEvent event) -> {
            if (event.getLevel() instanceof Level level && !GetSpawnersMod.beforeBreak(level,
                    event.getPlayer(), event.getPos(), event.getState(), level.getBlockEntity(event.getPos()))) {
                event.setCanceled(true);
            }
        });
        bus.addListener((BlockDropsEvent event) -> {
            if (GetSpawnersMod.shouldSuppressExperience(event.getLevel(), event.getPos())) {
                event.setDroppedExperience(0);
            }
            GetSpawnersMod.afterBreak(event.getLevel(), event.getPos());
        });
        bus.addListener((PlayerInteractEvent.RightClickBlock event) -> {
            if (GetSpawnersMod.checkPlacement(event.getEntity(), event.getLevel(), event.getHand()) == InteractionResult.FAIL) {
                event.setCancellationResult(InteractionResult.FAIL);
                event.setCanceled(true);
            }
        });
        bus.addListener((ServerTickEvent.Post event) -> GetSpawnersMod.clearTransientState());
        bus.addListener((ServerStartingEvent event) -> GetSpawnersMod.clearTransientState());
        bus.addListener((ServerStoppedEvent event) -> GetSpawnersMod.clearTransientState());
        bus.addListener((ServerStartedEvent event) -> ModrinthUpdateChecker.checkOnceAsync());
    }

    static Path configDirectory() {
        return FMLPaths.CONFIGDIR.get();
    }

    static boolean hasLuckPerms() {
        return ModList.get().isLoaded("luckperms");
    }

    static boolean checkPermission(ServerPlayer player, String permission, boolean fallback) {
        return LuckPermsIntegration.check(player, permission, fallback);
    }

    static String loader() {
        return "neoforge";
    }

    static String version() {
        return ModList.get().getModContainerById(GetSpawnersMod.MOD_ID)
                .map(container -> container.getModInfo().getVersion().toString()).orElse("unknown");
    }

    static int compareVersions(String first, String second) {
        return new DefaultArtifactVersion(first).compareTo(new DefaultArtifactVersion(second));
    }
}
