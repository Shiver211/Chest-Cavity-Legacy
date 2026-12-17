package com.shiver.chestcavity.organ;

import com.shiver.chestcavity.ability.ActiveOrganAbilities;
import com.shiver.chestcavity.capability.ChestCavityData;
import com.shiver.chestcavity.capability.ChestCavityHelper;
import com.shiver.chestcavity.capability.IChestCavity;
import com.shiver.chestcavity.chest.types.ChestCavityType;
import com.shiver.chestcavity.config.CCConfig;
import com.shiver.chestcavity.data.DataLoaders;
import com.shiver.chestcavity.network.ChestCavityNetwork;
import com.shiver.chestcavity.potion.WaterVulnerability;
import com.shiver.chestcavity.registry.CCOrganScores;
import com.shiver.chestcavity.registry.CCPotions;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.item.EntityEnderCrystal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.FoodStats;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

import java.util.List;

/**
 * 负责在每个游戏刻推进胸腔相关的持续性效果与生存逻辑。
 */
public final class OrganTickController {

    private static final DamageSource HEART_BLEED_DAMAGE = new DamageSource("cc_heartbleed").setDamageBypassesArmor();
    private static final int HYDROPHOBIA_INTERVAL_TICKS = 20;

    private OrganTickController() {
    }

    /**
     * 在每个 tick 处理一个实体胸腔的全部持续逻辑。
     *
     * @param entity 要处理的实体。
     * @param chestCavity 实体胸腔数据。
     */
    public static void tick(EntityLivingBase entity, IChestCavity chestCavity) {
        if (chestCavity instanceof ChestCavityData && canSkipCleanUnopenedTick(entity, (ChestCavityData) chestCavity)) {
            return;
        }
        ensureOrganScoresUpToDate(chestCavity);
        boolean scoreChanges = ChestCavityHelper.hasScoreChanges(chestCavity);

        if (!entity.world.isRemote) {
            if (entity instanceof EntityPlayer && chestCavity instanceof ChestCavityData
                    && ((ChestCavityData) chestCavity).hasPendingRespawnReturns()) {
                OrganLifecycleController.deliverPendingRespawnReturns((EntityPlayer) entity);
            }
            ChestCavityType type = ChestCavityHelper.getChestCavityType(chestCavity);
            if (OrganAttributeController.shouldRefresh(entity, chestCavity, scoreChanges)) {
                OrganAttributeController.apply(entity, chestCavity, type);
            }
            if (scoreChanges && chestCavity.getOldOrganScore(CCOrganScores.INCOMPATIBILITY) != chestCavity.getOrganScore(CCOrganScores.INCOMPATIBILITY)) {
                entity.removePotionEffect(CCPotions.ORGAN_REJECTION);
            }
            tickBasicSurvival(entity, chestCavity, type);
            tickFiltration(entity, chestCavity, type);
            tickProjectileQueue(entity, chestCavity);
            chestCavity.tickAbilityCooldowns();
            tickPassiveEffects(entity, chestCavity, type);
            tickOrganRejection(entity, chestCavity);
        }

        OrganMovementController.applyBuoyancy(entity, chestCavity);

        if (scoreChanges) {
            onScoreChanged(chestCavity);
            chestCavity.copyCurrentScoresToOld();
            if (!entity.world.isRemote) {
                ChestCavityNetwork.sendChestCavitySync(entity);
            }
        }
    }

    /**
     * 未开胸且无脏状态/无活跃队列/无冷却/无排异水敏效果的实体走零开销快路径。
     */
    private static boolean canSkipCleanUnopenedTick(EntityLivingBase entity, ChestCavityData data) {
        if (data.isOpened()
                || data.needsScoreRecalculation(DataLoaders.getDataVersion())
                || data.hasScoreChanges()
                || data.isAttributeModifiersDirty()
                || data.hasProjectileQueue()
                || data.hasAbilityCooldowns()
                || data.hasPendingRespawnReturns()
                || data.getConnectedCrystalId() >= 0) {
            return false;
        }
        if (entity.world.isRemote) {
            return true;
        }
        return data.getOrganScore(CCOrganScores.INCOMPATIBILITY) <= 0.0F
                && !entity.isPotionActive(CCPotions.ORGAN_REJECTION)
                && !entity.isPotionActive(CCPotions.WATER_VULNERABILITY);
    }

    /**
     * 断开胸腔与当前连接末地水晶之间的链接。
     *
     * @param chestCavity 要处理的胸腔数据。
     */
    public static void disconnectCrystal(IChestCavity chestCavity) {
        if (chestCavity == null) {
            return;
        }
        EntityLivingBase owner = chestCavity.getOwner();
        EntityEnderCrystal crystal = null;
        if (chestCavity instanceof ChestCavityData) {
            crystal = ((ChestCavityData) chestCavity).getConnectedCrystalRef();
        }
        if (crystal == null && owner != null) {
            crystal = getConnectedCrystal(owner, chestCavity);
        }
        if (crystal != null && crystal.isEntityAlive()) {
            crystal.setBeamTarget(null);
        }
        chestCavity.setConnectedCrystalId(-1);
    }

    /**
     * 确保胸腔分数已按当前数据版本重新计算。
     *
     * @param chestCavity 要检查的胸腔数据。
     */
    private static void ensureOrganScoresUpToDate(IChestCavity chestCavity) {
        if (chestCavity instanceof ChestCavityData) {
            ChestCavityData data = (ChestCavityData) chestCavity;
            if (!data.needsScoreRecalculation(DataLoaders.getDataVersion())) {
                return;
            }
        }
        ChestCavityHelper.recalculateOrganScores(chestCavity);
    }

    /**
     * 处理器官排异药水的施加与移除。
     *
     * @param entity 目标实体。
     * @param chestCavity 实体胸腔数据。
     */
    private static void tickOrganRejection(EntityLivingBase entity, IChestCavity chestCavity) {
        if (CCConfig.DISABLE_ORGAN_REJECTION) {
            if (entity.isPotionActive(CCPotions.ORGAN_REJECTION)) {
                entity.removePotionEffect(CCPotions.ORGAN_REJECTION);
            }
            return;
        }

        float incompatibility = chestCavity.getOrganScore(CCOrganScores.INCOMPATIBILITY);
        if (incompatibility <= 0.0F) {
            if (entity.isPotionActive(CCPotions.ORGAN_REJECTION)) {
                entity.removePotionEffect(CCPotions.ORGAN_REJECTION);
            }
            return;
        }

        if (!entity.isPotionActive(CCPotions.ORGAN_REJECTION)) {
            int duration = Math.max(1, (int) (CCConfig.ORGAN_REJECTION_RATE / incompatibility));
            entity.addPotionEffect(new PotionEffect(CCPotions.ORGAN_REJECTION, duration, 0, false, true));
        }
    }

    /**
     * 处理过滤分数不足导致的血液中毒逻辑。
     *
     * @param entity 目标实体。
     * @param chestCavity 实体胸腔数据。
     */
    private static void tickFiltration(EntityLivingBase entity, IChestCavity chestCavity, ChestCavityType type) {
        float defaultFiltration = type.getDefaultOrganScore(CCOrganScores.FILTRATION);
        if (!chestCavity.isOpened() || defaultFiltration <= 0.0F) {
            chestCavity.setBloodPoisonTimer(0);
            return;
        }

        float ratio = chestCavity.getOrganScore(CCOrganScores.FILTRATION) / defaultFiltration;
        if (ratio >= 1.0F) {
            chestCavity.setBloodPoisonTimer(0);
            return;
        }

        int timer = chestCavity.getBloodPoisonTimer() + 1;
        if (timer >= CCConfig.KIDNEY_RATE) {
            int duration = Math.max(1, (int) (48.0F * (1.0F - ratio)));
            entity.addPotionEffect(new PotionEffect(MobEffects.POISON, duration, 0, false, true));
            timer = 0;
        }
        chestCavity.setBloodPoisonTimer(timer);
    }

    public static int applyBreathInWater(EntityLivingBase entity, int oldAir, int vanillaNewAir) {
        IChestCavity chestCavity = ChestCavityHelper.getOrNull(entity);
        if (chestCavity == null || !chestCavity.isOpened()) {
            return vanillaNewAir;
        }

        ChestCavityType type = ChestCavityHelper.getChestCavityType(chestCavity);
        if (type.getDefaultOrganScore(CCOrganScores.BREATH_CAPACITY) == chestCavity.getOrganScore(CCOrganScores.BREATH_CAPACITY)
                && type.getDefaultOrganScore(CCOrganScores.WATER_BREATH) == chestCavity.getOrganScore(CCOrganScores.WATER_BREATH)) {
            return vanillaNewAir;
        }

        OrganFormulas.BreathTick tick = OrganFormulas.applyBreathInWater(
                oldAir,
                vanillaNewAir,
                chestCavity.getOrganScore(CCOrganScores.BREATH_CAPACITY),
                chestCavity.getOrganScore(CCOrganScores.WATER_BREATH),
                entity.isSprinting(),
                chestCavity.getLungRemainder(),
                OrganFormulas.MAX_AIR);
        chestCavity.setLungRemainder(tick.remainder);
        if (tick.drown) {
            entity.attackEntityFrom(DamageSource.DROWN, 2.0F);
        }
        return tick.air;
    }

    public static int applyLandAirRestore(EntityLivingBase entity, int currentAir) {
        IChestCavity chestCavity = ChestCavityHelper.getOrNull(entity);
        if (chestCavity == null || !chestCavity.isOpened()) {
            return OrganFormulas.MAX_AIR;
        }

        ChestCavityType type = ChestCavityHelper.getChestCavityType(chestCavity);
        if (type.getDefaultOrganScore(CCOrganScores.BREATH_RECOVERY) == chestCavity.getOrganScore(CCOrganScores.BREATH_RECOVERY)
                && type.getDefaultOrganScore(CCOrganScores.BREATH_CAPACITY) == chestCavity.getOrganScore(CCOrganScores.BREATH_CAPACITY)
                && type.getDefaultOrganScore(CCOrganScores.WATER_BREATH) == chestCavity.getOrganScore(CCOrganScores.WATER_BREATH)) {
            return OrganFormulas.MAX_AIR;
        }

        int respiration = EnchantmentHelper.getRespirationModifier(entity);
        boolean respirationCancels = respiration > 0 && entity.getRNG().nextInt(respiration + 1) != 0;
        OrganFormulas.BreathTick tick = OrganFormulas.applyBreathOnLand(
                currentAir,
                OrganFormulas.LAND_AIR_GAIN,
                chestCavity.getOrganScore(CCOrganScores.BREATH_RECOVERY),
                chestCavity.getOrganScore(CCOrganScores.BREATH_CAPACITY),
                chestCavity.getOrganScore(CCOrganScores.WATER_BREATH),
                entity.isSprinting(),
                entity.isWet(),
                entity.isPotionActive(MobEffects.WATER_BREATHING),
                respirationCancels,
                chestCavity.getLungRemainder(),
                OrganFormulas.MAX_AIR);
        chestCavity.setLungRemainder(tick.remainder);
        if (tick.drown) {
            entity.attackEntityFrom(DamageSource.DROWN, 2.0F);
        }
        return tick.air;
    }

    /**
     * 处理发光、亲水恐水、光合作用等被动效果。
     *
     * @param entity 目标实体。
     * @param chestCavity 实体胸腔数据。
     */
    private static void tickPassiveEffects(EntityLivingBase entity, IChestCavity chestCavity, ChestCavityType type) {
        if (!chestCavity.isOpened()) {
            if (entity.isPotionActive(CCPotions.WATER_VULNERABILITY)) {
                entity.removePotionEffect(CCPotions.WATER_VULNERABILITY);
            }
            return;
        }

        float glowing = chestCavity.getOrganScore(CCOrganScores.GLOWING);
        if (glowing > 0.0F && !entity.isPotionActive(MobEffects.GLOWING)) {
            entity.addPotionEffect(new PotionEffect(MobEffects.GLOWING, 200, 0, false, true));
        }

        float hydroallergenic = chestCavity.getOrganScore(CCOrganScores.HYDROALLERGENIC);
        if (hydroallergenic > 0.0F && entity.isWet()) {
            int amplifier = Math.max(1, Math.round(hydroallergenic * 10));
            PotionEffect active = entity.getActivePotionEffect(CCPotions.WATER_VULNERABILITY);
            if (active == null || active.getAmplifier() != amplifier || active.getDuration() <= 20) {
                if (active != null && active.getAmplifier() != amplifier) {
                    entity.removePotionEffect(CCPotions.WATER_VULNERABILITY);
                }
                entity.addPotionEffect(new PotionEffect(
                        CCPotions.WATER_VULNERABILITY,
                        WaterVulnerability.getAlignedDuration(amplifier),
                        amplifier,
                        false,
                        true));
            }
        } else if (entity.isPotionActive(CCPotions.WATER_VULNERABILITY)) {
            entity.removePotionEffect(CCPotions.WATER_VULNERABILITY);
        }

        float hydrophobia = chestCavity.getOrganScore(CCOrganScores.HYDROPHOBIA);
        if (hydrophobia > 0.0F
                && type.getDefaultOrganScore(CCOrganScores.HYDROPHOBIA) <= 0.0F
                && entity.isWet()
                && entity.ticksExisted % HYDROPHOBIA_INTERVAL_TICKS == 0) {
            OrganMovementController.attemptRandomTeleport(entity, hydrophobia * CCConfig.ARROW_DODGE_DISTANCE);
        }

        tickPhotosynthesis(entity, chestCavity, type);
        tickCrystalsynthesis(entity, chestCavity);
    }

    /**
     * 按固定频率从投射物队列中取出并执行能力。
     *
     * @param entity 目标实体。
     * @param chestCavity 实体胸腔数据。
     */
    private static void tickProjectileQueue(EntityLivingBase entity, IChestCavity chestCavity) {
        if (entity.ticksExisted % 5 != 0) {
            return;
        }
        String abilityId = chestCavity.pollProjectileAbility();
        if (abilityId != null) {
            ActiveOrganAbilities.fireQueuedProjectile(entity, abilityId);
        }
    }

    /**
     * 在分数变更后重置与其相关的计时器。
     *
     * @param chestCavity 要处理的胸腔数据。
     */
    private static void onScoreChanged(IChestCavity chestCavity) {
        if (chestCavity.getOrganScore(CCOrganScores.FILTRATION) >= chestCavity.getOldOrganScore(CCOrganScores.FILTRATION)) {
            chestCavity.setBloodPoisonTimer(0);
        }
        if (chestCavity.getOrganScore(CCOrganScores.HEALTH) > 0.0F) {
            chestCavity.setHeartBleedTimer(0);
        }
    }

    /**
     * 处理缺失关键器官时的基础生存惩罚。
     *
     * @param entity 目标实体。
     * @param chestCavity 实体胸腔数据。
     */
    private static void tickBasicSurvival(EntityLivingBase entity, IChestCavity chestCavity, ChestCavityType type) {
        float defaultHealth = type.getDefaultOrganScore(CCOrganScores.HEALTH);
        boolean missingRequiredHeart = chestCavity.isOpened()
                && defaultHealth > 0.0F
                && chestCavity.getOrganScore(CCOrganScores.HEALTH) <= 0.0F;

        if (!missingRequiredHeart || entity.getHealth() <= 0.0F) {
            if (chestCavity.getHeartBleedTimer() != 0) {
                chestCavity.setHeartBleedTimer(0);
            }
            return;
        }

        if (entity.ticksExisted % Math.max(1, CCConfig.HEARTBLEED_RATE) != 0) {
            return;
        }

        int bleedLevel = chestCavity.getHeartBleedTimer() + 1;
        chestCavity.setHeartBleedTimer(bleedLevel);
        int cap = type.getHeartBleedCap();
        entity.attackEntityFrom(HEART_BLEED_DAMAGE, cap == Integer.MAX_VALUE ? bleedLevel : Math.min(bleedLevel, cap));
    }

    /**
     * 处理光合作用带来的饱食或治疗效果。
     *
     * @param entity 目标实体。
     * @param chestCavity 实体胸腔数据。
     * @param type 当前胸腔类型。
     */
    private static void tickPhotosynthesis(EntityLivingBase entity, IChestCavity chestCavity, ChestCavityType type) {
        float photosynthesis = chestCavity.getOrganScore(CCOrganScores.PHOTOSYNTHESIS)
                - type.getDefaultOrganScore(CCOrganScores.PHOTOSYNTHESIS);
        if (photosynthesis <= 0.0F) {
            chestCavity.setPhotosynthesisProgress(0);
            return;
        }

        int light;
        BlockPos.PooledMutableBlockPos pos = BlockPos.PooledMutableBlockPos.retain(entity.posX, entity.posY, entity.posZ);
        try {
            light = entity.world.getLight(pos);
        } finally {
            pos.release();
        }
        if (light <= 0) {
            return;
        }

        int progress = chestCavity.getPhotosynthesisProgress() + Math.max(1, Math.round(photosynthesis * light));
        int threshold = Math.max(1, CCConfig.PHOTOSYNTHESIS_FREQUENCY * 8 * 15);
        if (progress < threshold) {
            chestCavity.setPhotosynthesisProgress(progress);
            return;
        }

        chestCavity.setPhotosynthesisProgress(0);
        if (entity instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) entity;
            FoodStats foodStats = player.getFoodStats();
            if (foodStats.needFood()) {
                foodStats.addStats(1, 0.0F);
            } else if (foodStats.getSaturationLevel() < 20.0F) {
                foodStats.addStats(1, 0.5F);
            } else if (player.shouldHeal()) {
                player.heal(1.0F);
            }
        } else if (entity.getHealth() < entity.getMaxHealth()) {
            entity.heal(1.0F);
        }
    }

    /**
     * 处理结晶合成与末地水晶连线带来的回复逻辑。
     *
     * @param entity 目标实体。
     * @param chestCavity 实体胸腔数据。
     */
    private static void tickCrystalsynthesis(EntityLivingBase entity, IChestCavity chestCavity) {
        float crystalsynthesis = chestCavity.getOrganScore(CCOrganScores.CRYSTALSYNTHESIS);
        double range = Math.max(0.0D, CCConfig.CRYSTALSYNTHESIS_RANGE);
        double rangeSq = range * range;

        if (chestCavity.getConnectedCrystalId() >= 0) {
            boolean crossDimension = chestCavity instanceof ChestCavityData
                    && ((ChestCavityData) chestCavity).getConnectedCrystalDimension() != Integer.MIN_VALUE
                    && ((ChestCavityData) chestCavity).getConnectedCrystalDimension() != entity.dimension;
            if (crossDimension) {
                disconnectCrystal(chestCavity);
            } else {
                EntityEnderCrystal connectedCrystal = getConnectedCrystal(entity, chestCavity);
                if (connectedCrystal != null) {
                    if (crystalsynthesis <= 0.0F || connectedCrystal.getDistanceSq(entity) > rangeSq) {
                        disconnectCrystal(chestCavity);
                    } else {
                        updateCrystalBeamTarget(connectedCrystal, entity);
                    }
                } else {
                    boolean crystalDestroyed = wasConnectedCrystalDestroyed(entity, chestCavity, rangeSq);
                    disconnectCrystal(chestCavity);
                    if (crystalDestroyed && crystalsynthesis > 0.0F) {
                        entity.attackEntityFrom(DamageSource.STARVE, crystalsynthesis * 2.0F);
                    }
                }
            }
        }

        if (crystalsynthesis <= 0.0F || entity instanceof EntityDragon
                || entity.ticksExisted % Math.max(1, CCConfig.CRYSTALSYNTHESIS_FREQUENCY) != 0) {
            return;
        }

        EntityEnderCrystal connectedCrystal = findNearestCrystal(entity, range, rangeSq);
        if (connectedCrystal == null) {
            disconnectCrystal(chestCavity);
            return;
        }
        EntityEnderCrystal oldCrystal = getConnectedCrystal(entity, chestCavity);
        if (oldCrystal != null && oldCrystal != connectedCrystal) {
            oldCrystal.setBeamTarget(null);
        }
        if (chestCavity instanceof ChestCavityData) {
            ((ChestCavityData) chestCavity).setConnectedCrystal(connectedCrystal);
        } else {
            chestCavity.setConnectedCrystalId(connectedCrystal.getEntityId());
        }
        updateCrystalBeamTarget(connectedCrystal, entity);

        if (entity instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) entity;
            FoodStats foodStats = player.getFoodStats();
            long time = entity.world.getTotalWorldTime();
            if (foodStats.needFood()) {
                if (crystalsynthesis >= 5.0F
                        || time % (Math.max(1, CCConfig.CRYSTALSYNTHESIS_FREQUENCY) * 5L) < Math.max(1, CCConfig.CRYSTALSYNTHESIS_FREQUENCY) * crystalsynthesis) {
                    foodStats.addStats(1, 0.0F);
                }
            } else if (foodStats.getSaturationLevel() < foodStats.getFoodLevel()) {
                foodStats.addStats(1, crystalsynthesis / 10.0F);
            } else if (player.shouldHeal()) {
                player.heal(crystalsynthesis / 5.0F);
            }
            return;
        }

        if (entity.getHealth() < entity.getMaxHealth()) {
            entity.heal(crystalsynthesis / 5.0F);
        }
    }

    private static void updateCrystalBeamTarget(EntityEnderCrystal crystal, EntityLivingBase entity) {
        int bx = MathHelper.floor(entity.posX);
        int by = MathHelper.floor(entity.posY) - 2;
        int bz = MathHelper.floor(entity.posZ);
        BlockPos current = crystal.getBeamTarget();
        if (current == null || current.getX() != bx || current.getY() != by || current.getZ() != bz) {
            crystal.setBeamTarget(new BlockPos(bx, by, bz));
        }
    }

    /**
     * 判断已连接的末地水晶是否真正被摧毁，排除区块卸载、超距与跨维度造成的实体不可见。
     */
    private static boolean wasConnectedCrystalDestroyed(EntityLivingBase entity, IChestCavity chestCavity, double rangeSq) {
        if (entity.world == null) {
            return false;
        }
        int crystalId = chestCavity.getConnectedCrystalId();
        if (crystalId < 0) {
            return false;
        }
        Entity entityById = entity.world.getEntityByID(crystalId);
        if (entityById instanceof EntityEnderCrystal) {
            return entityById.isDead || !entityById.isEntityAlive();
        }
        if (chestCavity instanceof ChestCavityData) {
            ChestCavityData data = (ChestCavityData) chestCavity;
            EntityEnderCrystal ref = data.getConnectedCrystalRef();
            if (ref != null) {
                return ref.dimension == entity.dimension && ref.isDead;
            }
            BlockPos lastPos = data.getConnectedCrystalPos();
            if (lastPos != null) {
                if (!entity.world.isBlockLoaded(lastPos)) {
                    return false;
                }
                return entity.getDistanceSq(lastPos) <= rangeSq;
            }
        }
        return false;
    }

    /**
     * 按保存的实体 ID 获取当前连接的末地水晶。
     *
     * @param entity 持有胸腔的实体。
     * @param chestCavity 实体胸腔数据。
     * @return 当前连接的末地水晶；如果无效则返回 `null`。
     */
    private static EntityEnderCrystal getConnectedCrystal(EntityLivingBase entity, IChestCavity chestCavity) {
        int crystalId = chestCavity.getConnectedCrystalId();
        if (crystalId < 0 || entity.world == null) {
            return null;
        }
        if (chestCavity instanceof ChestCavityData) {
            int crystalDim = ((ChestCavityData) chestCavity).getConnectedCrystalDimension();
            if (crystalDim != Integer.MIN_VALUE && crystalDim != entity.dimension) {
                return null;
            }
        }
        Entity entityById = entity.world.getEntityByID(crystalId);
        return entityById instanceof EntityEnderCrystal && entityById.isEntityAlive()
                ? (EntityEnderCrystal) entityById
                : null;
    }

    /**
     * 在配置范围内查找距离实体最近的末地水晶。
     *
     * @param entity 目标实体。
     * @return 最近的末地水晶；如果不存在则返回 `null`。
     */
    private static EntityEnderCrystal findNearestCrystal(EntityLivingBase entity, double range, double rangeSq) {
        AxisAlignedBB box = entity.getEntityBoundingBox().grow(range);
        List<EntityEnderCrystal> crystals = entity.world.getEntitiesWithinAABB(EntityEnderCrystal.class, box);
        EntityEnderCrystal nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (EntityEnderCrystal crystal : crystals) {
            if (!crystal.isEntityAlive()) {
                continue;
            }
            double distance = crystal.getDistanceSq(entity);
            if (distance <= rangeSq && distance < nearestDistance) {
                nearest = crystal;
                nearestDistance = distance;
            }
        }
        return nearest;
    }
}
