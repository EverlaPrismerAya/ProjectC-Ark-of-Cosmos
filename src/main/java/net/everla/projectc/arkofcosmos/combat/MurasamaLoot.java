package net.everla.projectc.arkofcosmos.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.everla.projectc.arkofcosmos.combat.vanilla.AncientCityLoot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.*;
import net.minecraftforge.registries.RegistryObject;

public final class MurasamaLoot extends LootModifier {
    public static final RegistryObject<Codec<MurasamaLoot>> TYPE=AncientCityLoot.REGISTER.register("murasama",()->RecordCodecBuilder.create(i->codecStart(i).apply(i,MurasamaLoot::new)));
    public static void register(){} // Initialize on the mod construction thread before the registry is attached.
    public MurasamaLoot(LootItemCondition[] conditions){super(conditions);}
    @Override protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot,LootContext context){loot.add(ArkOfCosmos.MURASAMA.get().getDefaultInstance());return loot;}
    @Override public Codec<? extends IGlobalLootModifier> codec(){return TYPE.get();}
}
