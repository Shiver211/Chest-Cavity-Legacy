package com.shiver.chestcavity.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAreaEffectCloud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(EntityAreaEffectCloud.class)
public interface EntityAreaEffectCloudAccessor {

    @Accessor("reapplicationDelayMap")
    Map<Entity, Integer> chestcavity$getReapplicationDelayMap();
}
