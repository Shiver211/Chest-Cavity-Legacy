package com.shiver.chestcavity.organ;

import com.shiver.chestcavity.capability.ChestCavityData;
import com.shiver.chestcavity.capability.ChestCavityHelper;
import com.shiver.chestcavity.capability.IChestCavity;
import com.shiver.chestcavity.chest.types.ChestCavityType;
import com.shiver.chestcavity.config.CCConfig;
import com.shiver.chestcavity.registry.CCOrganScores;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;

import java.util.UUID;

/**
 * 负责把器官分数映射到实体属性修正器上。
 */
final class OrganAttributeController {

    private static final UUID HEALTH_MODIFIER_ID = UUID.fromString("1187ab41-0e24-42bb-a39d-fb3b5b5492d5");
    private static final UUID STRENGTH_MODIFIER_ID = UUID.fromString("90d594f2-eaf5-4dc4-b970-fd2e48c83328");
    private static final UUID SPEED_MODIFIER_ID = UUID.fromString("12a770fb-3062-4d2e-b921-a9a139882aa3");
    private static final UUID ATTACK_SPEED_MODIFIER_ID = UUID.fromString("709e3e77-0586-4304-80b5-d28bc477e947");
    private static final UUID LUCK_MODIFIER_ID = UUID.fromString("1dd5473d-d43b-4cf1-8600-f11372c4959a");
    private static final UUID KNOCKBACK_RESISTANCE_MODIFIER_ID = UUID.fromString("b54ff8c5-fb1d-40eb-9d41-c02580505470");
    private static final UUID NERVES_MOVEMENT_MODIFIER_ID = UUID.fromString("8f56feed-589f-416f-86c5-315765d41f57");
    private static final UUID SWIM_SPEED_MODIFIER_ID = UUID.fromString("32d5f52b-796a-4194-a8e3-1acb45f5a365");
    private static final int REFRESH_INTERVAL_TICKS = 20;

    private OrganAttributeController() {
    }

    /**
     * 判断当前 tick 是否需要重新刷新实体属性修正器。
     *
     * @param entity 目标实体。
     * @param chestCavity 实体胸腔数据。
     * @param scoreChanges 本 tick 是否检测到分数变化。
     * @return `true` 表示需要刷新属性。
     */
    static boolean shouldRefresh(EntityLivingBase entity, IChestCavity chestCavity, boolean scoreChanges) {
        if (chestCavity instanceof ChestCavityData) {
            ChestCavityData data = (ChestCavityData) chestCavity;
            if (scoreChanges) {
                data.markAttributeModifiersDirty();
            }
            return data.shouldRefreshAttributeModifiers(entity.ticksExisted, REFRESH_INTERVAL_TICKS);
        }
        return true;
    }

    /**
     * 按当前器官分数重建实体属性修正器。
     *
     * @param entity 目标实体。
     * @param chestCavity 实体胸腔数据。
     */
    static void apply(EntityLivingBase entity, IChestCavity chestCavity) {
        apply(entity, chestCavity, ChestCavityHelper.getChestCavityType(chestCavity));
    }

    static void apply(EntityLivingBase entity, IChestCavity chestCavity, ChestCavityType type) {
        if (type == null) {
            type = ChestCavityHelper.getChestCavityType(chestCavity);
        }
        IAttributeInstance maxHealthAttr = entity.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH);
        if (maxHealthAttr != null) {
            float healthModifier = (chestCavity.getOrganScore(CCOrganScores.HEALTH) - type.getDefaultOrganScore(CCOrganScores.HEALTH)) * CCConfig.HEART_HP;
            double otherModifiersValue = 0.0D;
            for (AttributeModifier mod : maxHealthAttr.getModifiers()) {
                if (!mod.getID().equals(HEALTH_MODIFIER_ID) && mod.getOperation() == 0) {
                    otherModifiersValue += mod.getAmount();
                }
            }
            float minModifier = 1.0F - (float) (maxHealthAttr.getBaseValue() + otherModifiersValue);
            applyScoreModifier(maxHealthAttr,
                    HEALTH_MODIFIER_ID,
                    "Chest Cavity health",
                    Math.max(minModifier, healthModifier));
        }
        applyScoreModifier(entity.getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE),
                STRENGTH_MODIFIER_ID,
                "Chest Cavity strength",
                (chestCavity.getOrganScore(CCOrganScores.STRENGTH) - type.getDefaultOrganScore(CCOrganScores.STRENGTH)) * CCConfig.MUSCLE_STRENGTH / 8.0F,
                1);
        applyScoreModifier(entity.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED),
                SPEED_MODIFIER_ID,
                "Chest Cavity speed",
                (chestCavity.getOrganScore(CCOrganScores.SPEED) - type.getDefaultOrganScore(CCOrganScores.SPEED)) * CCConfig.MUSCLE_SPEED / 8.0F,
                1);
        float defaultNerves = type.getDefaultOrganScore(CCOrganScores.NERVES);
        applyScoreModifier(entity.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED),
                NERVES_MOVEMENT_MODIFIER_ID,
                "Chest Cavity spine movement",
                defaultNerves != 0.0F && chestCavity.getOrganScore(CCOrganScores.NERVES) <= 0.0F ? -1.0F : 0.0F,
                2);
        applyScoreModifier(entity.getEntityAttribute(SharedMonsterAttributes.ATTACK_SPEED),
                ATTACK_SPEED_MODIFIER_ID,
                "Chest Cavity attack speed",
                (chestCavity.getOrganScore(CCOrganScores.NERVES) - defaultNerves) * CCConfig.NERVES_HASTE,
                1);
        applyScoreModifier(entity.getEntityAttribute(SharedMonsterAttributes.LUCK),
                LUCK_MODIFIER_ID,
                "Chest Cavity luck",
                (chestCavity.getOrganScore(CCOrganScores.LUCK) - type.getDefaultOrganScore(CCOrganScores.LUCK)) * CCConfig.APPENDIX_LUCK);
        applyScoreModifier(entity.getEntityAttribute(SharedMonsterAttributes.KNOCKBACK_RESISTANCE),
                KNOCKBACK_RESISTANCE_MODIFIER_ID,
                "Chest Cavity knockback resistance",
                (chestCavity.getOrganScore(CCOrganScores.KNOCKBACK_RESISTANT)
                        - type.getDefaultOrganScore(CCOrganScores.KNOCKBACK_RESISTANT)) * 0.1F);
        applyScoreModifier(entity.getEntityAttribute(EntityLivingBase.SWIM_SPEED),
                SWIM_SPEED_MODIFIER_ID,
                "Chest Cavity swim speed",
                Math.max(-0.95F, (chestCavity.getOrganScore(CCOrganScores.SWIM_SPEED)
                        - type.getDefaultOrganScore(CCOrganScores.SWIM_SPEED)) * CCConfig.SWIMSPEED_FACTOR / 8.0F));

        if (entity.isEntityAlive() && entity.getHealth() > entity.getMaxHealth()) {
            entity.setHealth(Math.max(1.0F, entity.getMaxHealth()));
        }
    }

    /**
     * 应用一个默认使用操作类型 `0` 的属性修正器。
     *
     * @param attribute 目标属性实例。
     * @param id 修正器 UUID。
     * @param name 修正器名称。
     * @param amount 修正值。
     */
    private static void applyScoreModifier(IAttributeInstance attribute, UUID id, String name, float amount) {
        applyScoreModifier(attribute, id, name, amount, 0);
    }

    /**
     * 按给定数值更新一个属性修正器，若值不变则跳过。
     *
     * @param attribute 目标属性实例。
     * @param id 修正器 UUID。
     * @param name 修正器名称。
     * @param amount 修正值。
     * @param operation 修正器操作类型。
     */
    private static void applyScoreModifier(IAttributeInstance attribute, UUID id, String name, float amount, int operation) {
        if (attribute == null) {
            return;
        }

        AttributeModifier oldModifier = attribute.getModifier(id);
        if (oldModifier != null && oldModifier.getAmount() == amount && oldModifier.getOperation() == operation) {
            return;
        }
        if (oldModifier != null) {
            attribute.removeModifier(oldModifier);
        }
        if (amount != 0.0F) {
            attribute.applyModifier(new AttributeModifier(id, name, amount, operation));
        }
    }
}
