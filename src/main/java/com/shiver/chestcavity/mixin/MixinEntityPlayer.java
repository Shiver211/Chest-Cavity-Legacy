package com.shiver.chestcavity.mixin;

import com.shiver.chestcavity.capability.ChestCavityHelper;
import com.shiver.chestcavity.organ.OrganCombatController;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EntityPlayer.class)
public abstract class MixinEntityPlayer extends EntityLivingBase {

    protected MixinEntityPlayer(World worldIn) {
        super(worldIn);
    }

    /**
     * Apply organ defense right before potion/enchantment calculations in
     * {@code EntityPlayer.damageEntity}, so unblockable sources such as FALL,
     * FLY_INTO_WALL, and ON_FIRE are never bypassed even when Forge skips
     * {@code ISpecialArmor.ArmorProperties.applyArmor}.
     */
    @Redirect(
            method = "damageEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/player/EntityPlayer;applyPotionDamageCalculations(Lnet/minecraft/util/DamageSource;F)F"
            )
    )
    private float chestcavity$applyDefenseBeforePotions(EntityPlayer self, DamageSource source, float damage) {
        float adjusted = OrganCombatController.applyDefense(ChestCavityHelper.getOrNull(self), source, damage);
        return this.applyPotionDamageCalculations(source, adjusted);
    }
}
