package com.shiver.chestcavity.entity;

import com.shiver.chestcavity.mixin.EntityAreaEffectCloudAccessor;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EntityAreaEffectCloud;
import net.minecraft.world.World;

/**
 * 龙息能力生成的区域效果云，自动免疫发射者本人避免近距离自伤。
 */
public class EntityDragonBreathCloud extends EntityAreaEffectCloud {

    public EntityDragonBreathCloud(World worldIn) {
        super(worldIn);
    }

    public EntityDragonBreathCloud(World worldIn, double x, double y, double z) {
        super(worldIn, x, y, z);
    }

    @Override
    public void onUpdate() {
        if (!this.world.isRemote) {
            EntityLivingBase owner = this.getOwner();
            if (owner != null && this instanceof EntityAreaEffectCloudAccessor) {
                ((EntityAreaEffectCloudAccessor) this).chestcavity$getReapplicationDelayMap()
                        .put(owner, Integer.MAX_VALUE);
            }
        }
        super.onUpdate();
    }
}
