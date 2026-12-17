package com.shiver.chestcavity.entity;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityLlamaSpit;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.ForgeEventFactory;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * 强力吐息能力生成的自定义投射物实体。
 */
public class EntityForcefulSpit extends EntityLlamaSpit {

    private EntityLivingBase forcefulOwner;
    private UUID ownerUuid;

    /**
     * 创建一个空的强力吐息实体，供反序列化使用。
     *
     * @param world 实体所在世界。
     */
    public EntityForcefulSpit(World world) {
        super(world);
    }

    /**
     * 创建一个带拥有者的强力吐息实体。
     *
     * @param world 实体所在世界。
     * @param owner 发射吐息的拥有者。
     */
    public EntityForcefulSpit(World world, EntityLivingBase owner) {
        super(world);
        this.forcefulOwner = owner;
        this.ownerUuid = owner == null ? null : owner.getUniqueID();
        setPosition(owner.posX, owner.posY + owner.getEyeHeight() - 0.1D, owner.posZ);
        setSize(0.25F, 0.25F);
    }

    /**
     * 每 tick 更新实体位置与碰撞检测，正确排除 `forcefulOwner` 并按需恢复拥有者引用。
     */
    @Override
    public void onUpdate() {
        if (!this.world.isRemote) {
            this.setFlag(6, this.isGlowing());
        }
        this.onEntityUpdate();

        if (this.forcefulOwner == null && this.ownerUuid != null) {
            restoreOwnerFromSave();
        }

        Vec3d start = new Vec3d(this.posX, this.posY, this.posZ);
        Vec3d end = new Vec3d(this.posX + this.motionX, this.posY + this.motionY, this.posZ + this.motionZ);
        RayTraceResult raytraceresult = this.world.rayTraceBlocks(start, end);
        start = new Vec3d(this.posX, this.posY, this.posZ);
        end = new Vec3d(this.posX + this.motionX, this.posY + this.motionY, this.posZ + this.motionZ);

        if (raytraceresult != null) {
            end = new Vec3d(raytraceresult.hitVec.x, raytraceresult.hitVec.y, raytraceresult.hitVec.z);
        }

        Entity hitEntity = findHitEntity(start, end);
        if (hitEntity != null) {
            raytraceresult = new RayTraceResult(hitEntity);
        }

        if (raytraceresult != null && !ForgeEventFactory.onProjectileImpact(this, raytraceresult)) {
            this.onHit(raytraceresult);
        }

        this.posX += this.motionX;
        this.posY += this.motionY;
        this.posZ += this.motionZ;
        float horizontal = MathHelper.sqrt(this.motionX * this.motionX + this.motionZ * this.motionZ);
        this.rotationYaw = (float) (MathHelper.atan2(this.motionX, this.motionZ) * (180.0D / Math.PI));

        for (this.rotationPitch = (float) (MathHelper.atan2(this.motionY, horizontal) * (180.0D / Math.PI));
             this.rotationPitch - this.prevRotationPitch < -180.0F;
             this.prevRotationPitch -= 360.0F) {
            // wrap pitch
        }
        while (this.rotationPitch - this.prevRotationPitch >= 180.0F) {
            this.prevRotationPitch += 360.0F;
        }
        while (this.rotationYaw - this.prevRotationYaw < -180.0F) {
            this.prevRotationYaw -= 360.0F;
        }
        while (this.rotationYaw - this.prevRotationYaw >= 180.0F) {
            this.prevRotationYaw += 360.0F;
        }

        this.rotationPitch = this.prevRotationPitch + (this.rotationPitch - this.prevRotationPitch) * 0.2F;
        this.rotationYaw = this.prevRotationYaw + (this.rotationYaw - this.prevRotationYaw) * 0.2F;

        if (!this.world.isMaterialInBB(this.getEntityBoundingBox(), Material.AIR)) {
            this.setDead();
        } else if (this.isInWater()) {
            this.setDead();
        } else {
            this.motionX *= 0.9900000095367432D;
            this.motionY *= 0.9900000095367432D;
            this.motionZ *= 0.9900000095367432D;

            if (!this.hasNoGravity()) {
                this.motionY -= 0.05999999865889549D;
            }

            this.setPosition(this.posX, this.posY, this.posZ);
        }
    }

    /**
     * 在射线轨迹上查找命中的非发射者实体。
     */
    @Nullable
    private Entity findHitEntity(Vec3d start, Vec3d end) {
        Entity closest = null;
        List<Entity> candidates = this.world.getEntitiesWithinAABBExcludingEntity(
                this,
                this.getEntityBoundingBox().expand(this.motionX, this.motionY, this.motionZ).grow(1.0D));
        double closestDistSq = 0.0D;

        for (Entity candidate : candidates) {
            if (!candidate.canBeCollidedWith() || isOwner(candidate)) {
                continue;
            }
            AxisAlignedBB box = candidate.getEntityBoundingBox().grow(0.30000001192092896D);
            RayTraceResult intercept = box.calculateIntercept(start, end);
            if (intercept != null) {
                double distSq = start.squareDistanceTo(intercept.hitVec);
                if (distSq < closestDistSq || closestDistSq == 0.0D) {
                    closest = candidate;
                    closestDistSq = distSq;
                }
            }
        }
        return closest;
    }

    private boolean isOwner(Entity entity) {
        if (entity == null) {
            return false;
        }
        if (entity == this.forcefulOwner || entity == this.owner) {
            return true;
        }
        return this.ownerUuid != null && this.ownerUuid.equals(entity.getUniqueID());
    }

    /**
     * 处理吐息命中后的伤害与销毁逻辑；拥有者离线时退化为无主投射物伤害。
     *
     * @param result 命中结果。
     */
    @Override
    public void onHit(RayTraceResult result) {
        if (result == null) {
            return;
        }
        if (isOwner(result.entityHit)) {
            return;
        }

        if (result.entityHit != null) {
            DamageSource damageSource = DamageSource.causeIndirectDamage(this, forcefulOwner).setProjectile();
            result.entityHit.attackEntityFrom(damageSource, 1.0F);
        }

        if (!world.isRemote) {
            setDead();
        }
    }

    /**
     * 从 NBT 中读取吐息实体数据。
     *
     * @param compound 序列化后的实体数据。
     */
    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        super.readEntityFromNBT(compound);
        if (compound.hasKey("Owner", 10)) {
            NBTTagCompound ownerTag = compound.getCompoundTag("Owner");
            if (ownerTag.hasUniqueId("OwnerUUID")) {
                this.ownerUuid = ownerTag.getUniqueId("OwnerUUID");
            }
        }
    }

    /**
     * 将吐息实体数据写入 NBT。
     *
     * @param compound 要写入的 NBT。
     */
    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        super.writeEntityToNBT(compound);
        UUID uuid = forcefulOwner != null ? forcefulOwner.getUniqueID() : ownerUuid;
        if (uuid != null) {
            NBTTagCompound ownerTag = new NBTTagCompound();
            ownerTag.setUniqueId("OwnerUUID", uuid);
            compound.setTag("Owner", ownerTag);
        }
    }

    /**
     * 根据保存的 UUID 在世界中重新绑定吐息拥有者（未找到时保留 UUID，等待后续重试或退化为无主伤害）。
     */
    private void restoreOwnerFromSave() {
        if (ownerUuid == null || world == null) {
            return;
        }
        Entity resolved = null;
        if (world instanceof WorldServer) {
            resolved = ((WorldServer) world).getEntityFromUuid(ownerUuid);
        } else {
            resolved = world.getPlayerEntityByUUID(ownerUuid);
        }
        if (resolved instanceof EntityLivingBase) {
            this.forcefulOwner = (EntityLivingBase) resolved;
        }
    }
}
