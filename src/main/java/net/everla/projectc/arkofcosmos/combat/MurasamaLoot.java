package net.everla.projectc.arkofcosmos.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.everla.projectc.arkofcosmos.ProjectCCommonConfig;
import net.everla.projectc.arkofcosmos.combat.vanilla.AncientCityLoot;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.*;
import net.minecraftforge.registries.RegistryObject;

public final class MurasamaLoot extends LootModifier {
    public static final ResourceLocation OBTAINED=ResourceLocation.fromNamespaceAndPath(ArkOfCosmos.MOD_ID,"technical/murasama_obtained");
    private static final String GUARANTEE_USED="arkofcosmos_murasama_guarantee_used";
    public static final RegistryObject<Codec<MurasamaLoot>> TYPE=AncientCityLoot.REGISTER.register("murasama",()->RecordCodecBuilder.create(i->codecStart(i).apply(i,MurasamaLoot::new)));
    public static void register(){} // Initialize on the mod construction thread before the registry is attached.
    public MurasamaLoot(LootItemCondition[] conditions){super(conditions);}
    public static boolean guaranteeUsed(Player player){return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean(GUARANTEE_USED);}
    private static void consumeGuarantee(Player player){
        var data=player.getPersistentData();var persisted=data.getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putBoolean(GUARANTEE_USED,true);data.put(Player.PERSISTED_NBT_TAG,persisted);
    }
    @Override protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot,LootContext context){
        if(!(context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof ServerPlayer player))return loot;
        var obtained=player.server.getAdvancements().getAdvancement(OBTAINED);
        if(obtained==null||player.getAdvancements().getOrStartProgress(obtained).isDone())return loot;
        boolean guaranteed=!guaranteeUsed(player);
        if(guaranteed)consumeGuarantee(player);
        if(guaranteed||context.getRandom().nextFloat()<ProjectCCommonConfig.murasamaValue("loot_chance"))loot.add(ArkOfCosmos.MURASAMA.get().getDefaultInstance());
        return loot;
    }
    @Override public Codec<? extends IGlobalLootModifier> codec(){return TYPE.get();}
}
