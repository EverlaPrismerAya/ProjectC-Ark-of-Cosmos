package net.everla.projectc.arkofcosmos.revengeance;

import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.everla.projectc.arkofcosmos.ProjectCCommonConfig;
import net.everla.projectc.arkofcosmos.network.ArkNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Server-owned meters saved in the player's ForgeData; the client keeps a HUD copy. */
@Mod.EventBusSubscriber(modid = ArkOfCosmos.MOD_ID)
public final class CombatBoostData {
    private static final String RAGE = "arkofcosmos:rage_level";
    private static final String ADRENALINE = "arkofcosmos:adrenaline_level";

    private CombatBoostData() {}

    public static double rage(Player player) { return player.getPersistentData().getDouble(RAGE); }
    public static double adrenaline(Player player) { return player.getPersistentData().getDouble(ADRENALINE); }
    public static void setRage(Player player, double value) { set(player, RAGE, value, "rage"); }
    public static void setAdrenaline(Player player, double value) { set(player, ADRENALINE, value, "adrenaline"); }

    private static void set(Player player, String key, double value, String kind) {
        if (player.level().isClientSide()) return;
        double bounded = Double.isFinite(value)
                ? Math.max(0, Math.min(ProjectCCommonConfig.boost(kind, "required_charge"), value)) : 0;
        if (Double.compare(player.getPersistentData().getDouble(key), bounded) == 0) return;
        player.getPersistentData().putDouble(key, bounded);
        sync(player);
    }

    public static void receive(Player player, double rage, double adrenaline) {
        if (!player.level().isClientSide()) return;
        player.getPersistentData().putDouble(RAGE, rage);
        player.getPersistentData().putDouble(ADRENALINE, adrenaline);
    }

    private static void sync(Player player) {
        if (player instanceof ServerPlayer server && server.connection != null) ArkNetwork.combatMeters(server, rage(player), adrenaline(player));
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) { sync(event.getEntity()); }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) { sync(event.getEntity()); }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) { sync(event.getEntity()); }
}
