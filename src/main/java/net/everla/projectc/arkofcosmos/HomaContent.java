package net.everla.projectc.arkofcosmos;

import net.everla.projectc.arkofcosmos.homa.*;
import net.everla.projectc.arkofcosmos.item.HomaStaffItem;
import net.minecraft.core.particles.*;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.*;

public final class HomaContent {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ArkOfCosmos.MOD_ID);
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, ArkOfCosmos.MOD_ID);
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, ArkOfCosmos.MOD_ID);
    public static final RegistryObject<Item> HOMA_STAFF = ITEMS.register("homa_staff", HomaStaffItem::new);
    public static final RegistryObject<MobEffect> HOMA_PASSIVE = EFFECTS.register("homa_passive", () -> new HomaEffect(HomaEffect.Kind.PASSIVE));
    public static final RegistryObject<MobEffect> HOMA_ACTIVE = EFFECTS.register("homa_active", () -> new HomaEffect(HomaEffect.Kind.ACTIVE));
    public static final RegistryObject<MobEffect> BLOOD_BLOSSOM = EFFECTS.register("blood_blossom", () -> new HomaEffect(HomaEffect.Kind.BLOSSOM));
    public static final RegistryObject<SimpleParticleType> FIRE_BUTTERFLY = PARTICLES.register("fire_butterfly", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> GOLD_BUTTERFLY = PARTICLES.register("gold_butterfly", () -> new SimpleParticleType(false));

    public static final RegistryObject<SimpleParticleType> SPIRIT_SOOTHER = PARTICLES.register("homa_spirit_soother", () -> new SimpleParticleType(true));

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        EFFECTS.register(bus);
        PARTICLES.register(bus);
    }
    private HomaContent() {}
}
