package net.everla.projectc.arkofcosmos.mixin.compact.attributeslib;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Scope AttributesLib's vanilla attack-strength bridge to one full-strength slash. */
@Pseudo
@Mixin(targets="dev.shadowsoffire.attributeslib.AttributesLib",remap=false)
public interface AttributesLibAttackStrengthAccessor {
    @Accessor("localAtkStrength") static float murasama$getStrength(){throw new AssertionError();}
    @Accessor("localAtkStrength") static void murasama$setStrength(float strength){throw new AssertionError();}
}
