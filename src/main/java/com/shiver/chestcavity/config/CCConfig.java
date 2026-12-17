package com.shiver.chestcavity.config;

import com.shiver.chestcavity.Tags;
import com.shiver.chestcavity.network.ChestCavityNetwork;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.io.File;

/**
 * Runtime configuration loaded from config/chestcavity.cfg.
 */
@Mod.EventBusSubscriber(modid = Tags.MOD_ID)
public final class CCConfig {

    public static String DEFAULT_CHEST_CAVITY = "dirt";
    public static float ORGAN_BUNDLE_LOOTING_BOOST = 0.04F;
    public static float UNIVERSAL_DONOR_RATE = 0.1F;
    public static int ORGAN_REJECTION_DAMAGE = 2;
    public static int ORGAN_REJECTION_RATE = 600;
    public static int HEARTBLEED_RATE = 20;
    public static int KIDNEY_RATE = 60;
    public static float FILTRATION_DURATION_FACTOR = 1.0F;
    public static float APPENDIX_LUCK = 0.1F;
    public static float HEART_HP = 4.0F;
    public static float MUSCLE_STRENGTH = 1.0F;
    public static float MUSCLE_SPEED = 0.5F;
    public static float NERVES_HASTE = 0.1F;
    public static float BONE_DEFENSE = 0.5F;
    public static float RISK_OF_PRIONS = 0.01F;
    public static int CHEST_OPENER_ABSOLUTE_HEALTH_THRESHOLD = 20;
    public static float CHEST_OPENER_FRACTIONAL_HEALTH_THRESHOLD = 0.5F;
    public static float CHEST_OPENER_DAMAGE = 4.0F;
    public static boolean CHEST_OPENER_LETHAL = false;
    public static boolean CAN_OPEN_OTHER_PLAYERS = false;
    public static boolean KEEP_CHEST_CAVITY = false;
    public static boolean DISABLE_ORGAN_REJECTION = false;

    public static int ARROW_DODGE_DISTANCE = 32;
    public static float BUFF_PURGING_DURATION_FACTOR = 0.5F;
    public static float BUOYANCY_LIFT = 0.015F;
    private static float localBuoyancyLift = 0.015F;
    public static int CRYSTALSYNTHESIS_RANGE = 32;
    public static int CRYSTALSYNTHESIS_FREQUENCY = 10;
    public static float FIREPROOF_DEFENSE = 0.75F;
    public static float IMPACT_DEFENSE = 0.75F;
    public static float IRON_REPAIR_PERCENT = 0.25F;
    public static float LAUNCHING_POWER = 0.1F;
    public static float LEAPING_POWER = 0.25F;
    public static float LIGHTWIEGHT_FACTOR = 0.25F;
    private static float localLightweightFactor = 0.25F;
    public static int MAX_TELEPORT_ATTEMPTS = 5;
    public static int PHOTOSYNTHESIS_FREQUENCY = 50;
    public static int RUMINATION_TIME = 400;
    public static int RUMINATION_GRASS_PER_SQUARE = 2;
    public static int RUMINATION_SQUARES_PER_STOMACH = 3;
    public static int SHULKER_BULLET_TARGETING_RANGE = 20;
    public static float SWIMSPEED_FACTOR = 1.0F;
    public static float WITHERED_DURATION_FACTOR = 0.5F;

    public static int ARROW_DODGE_COOLDOWN = 200;
    public static int DRAGON_BOMB_COOLDOWN = 200;
    public static int DRAGON_BREATH_COOLDOWN = 200;
    public static int EXPLOSION_COOLDOWN = 200;
    public static int FORCEFUL_SPIT_COOLDOWN = 20;
    public static int GHASTLY_COOLDOWN = 60;
    public static int IRON_REPAIR_COOLDOWN = 1200;
    public static int PYROMANCY_COOLDOWN = 78;
    public static int SHULKER_BULLET_COOLDOWN = 100;
    public static int SILK_COOLDOWN = 20;
    public static int VENOM_COOLDOWN = 40;

    private static Configuration configuration;

    private CCConfig() {
    }

    public static void load(File file) {
        configuration = new Configuration(file);
        sync();
    }

    @SubscribeEvent
    public static void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (Tags.MOD_ID.equals(event.getModID())) {
            sync();
            MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
            if (server != null && server.getPlayerList() != null) {
                for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
                    ChestCavityNetwork.sendMovementConfig(player);
                }
            }
        }
    }

    public static void sync() {
        if (configuration == null) {
            return;
        }

        DEFAULT_CHEST_CAVITY = configuration.getString("DEFAULT_CHEST_CAVITY", "core", "dirt",
                "Fallback chest cavity type id used when an entity has no assignment.");
        ORGAN_BUNDLE_LOOTING_BOOST = getFloat("core", "ORGAN_BUNDLE_LOOTING_BOOST", 0.04F, 0.0F, 1.0F,
                "Extra unopened organ-drop chance per looting level.");
        UNIVERSAL_DONOR_RATE = getFloat("core", "UNIVERSAL_DONOR_RATE", 0.1F, 0.0F, 1.0F,
                "Chance that a freshly opened cavity contains unmarked compatible organs.");
        ORGAN_REJECTION_DAMAGE = getInt("core", "ORGAN_REJECTION_DAMAGE", 2, 0, 1000,
                "Damage dealt by each organ-rejection tick.");
        ORGAN_REJECTION_RATE = getInt("core", "ORGAN_REJECTION_RATE", 600, 1, 72000,
                "Base rejection interval in ticks. Higher incompatibility shortens this.");
        HEARTBLEED_RATE = getInt("core", "HEARTBLEED_RATE", 20, 1, 72000,
                "How often missing a required heart deals damage, in ticks.");
        KIDNEY_RATE = getInt("core", "KIDNEY_RATE", 60, 1, 72000,
                "How often insufficient filtration applies poison, in ticks.");
        FILTRATION_DURATION_FACTOR = getFloat("core", "FILTRATION_DURATION_FACTOR", 1.0F, 0.0F, 100.0F,
                "How strongly extra filtration shortens poison duration.");
        APPENDIX_LUCK = getFloat("core", "APPENDIX_LUCK", 0.1F, 0.0F, 100.0F,
                "Luck attribute added per luck score.");
        HEART_HP = getFloat("core", "HEART_HP", 4.0F, 0.0F, 1024.0F,
                "Max health added per extra heart score.");
        MUSCLE_STRENGTH = getFloat("core", "MUSCLE_STRENGTH", 1.0F, 0.0F, 100.0F,
                "Attack damage multiplier contributed by 8 strength score.");
        MUSCLE_SPEED = getFloat("core", "MUSCLE_SPEED", 0.5F, 0.0F, 10.0F,
                "Movement speed multiplier contributed by 8 speed score.");
        NERVES_HASTE = getFloat("core", "NERVES_HASTE", 0.1F, 0.0F, 10.0F,
                "Attack and mining speed contributed by each nerve score.");
        BONE_DEFENSE = getFloat("core", "BONE_DEFENSE", 0.5F, 0.0F, 0.99F,
                "Damage reduction from 4 extra defense score.");
        RISK_OF_PRIONS = getFloat("core", "RISK_OF_PRIONS", 0.01F, 0.0F, 1.0F,
                "Chance that eating human organs inflicts a long debuff.");
        CHEST_OPENER_ABSOLUTE_HEALTH_THRESHOLD = getInt("core", "CHEST_OPENER_ABSOLUTE_HEALTH_THRESHOLD", 20, 0, 100000,
                "Absolute health at or below which another entity can be opened.");
        CHEST_OPENER_FRACTIONAL_HEALTH_THRESHOLD = getFloat("core", "CHEST_OPENER_FRACTIONAL_HEALTH_THRESHOLD", 0.5F, 0.0F, 1.0F,
                "Health fraction at or below which another entity can be opened.");
        CHEST_OPENER_DAMAGE = getFloat("core", "CHEST_OPENER_DAMAGE", 4.0F, 0.0F, 10000.0F,
                "Damage dealt when opening a chest cavity without ease of access.");
        CHEST_OPENER_LETHAL = configuration.getBoolean("CHEST_OPENER_LETHAL", "core", false,
                "Whether opening a chest cavity is allowed to deal lethal damage.");
        CAN_OPEN_OTHER_PLAYERS = configuration.getBoolean("CAN_OPEN_OTHER_PLAYERS", "core", false,
                "Allow opening another player's chest cavity.");
        KEEP_CHEST_CAVITY = configuration.getBoolean("KEEP_CHEST_CAVITY", "core", false,
                "Keep the player's organs after death.");
        DISABLE_ORGAN_REJECTION = configuration.getBoolean("DISABLE_ORGAN_REJECTION", "core", false,
                "Disable organ rejection damage entirely.");

        ARROW_DODGE_DISTANCE = getInt("more", "ARROW_DODGE_DISTANCE", 32, 1, 256,
                "Teleport range used when dodging projectiles.");
        BUFF_PURGING_DURATION_FACTOR = getFloat("more", "BUFF_PURGING_DURATION_FACTOR", 0.5F, 0.0F, 100.0F,
                "How strongly buff purging shortens beneficial effects.");
        BUOYANCY_LIFT = getFloat("more", "BUOYANCY_LIFT", 0.015F, 0.0F, 1.0F,
                "Upward velocity per extra buoyancy score while airborne.");
        localBuoyancyLift = BUOYANCY_LIFT;
        CRYSTALSYNTHESIS_RANGE = getInt("more", "CRYSTALSYNTHESIS_RANGE", 32, 1, 256,
                "Range for linking to an end crystal.");
        CRYSTALSYNTHESIS_FREQUENCY = getInt("more", "CRYSTALSYNTHESIS_FREQUENCY", 10, 1, 72000,
                "How often the end-crystal link is updated, in ticks.");
        FIREPROOF_DEFENSE = getFloat("more", "FIREPROOF_DEFENSE", 0.75F, 0.0F, 0.99F,
                "Fire damage reduction from 4 fire-resistant score.");
        IMPACT_DEFENSE = getFloat("more", "IMPACT_DEFENSE", 0.75F, 0.0F, 0.99F,
                "Fall/impact damage reduction from 4 impact-resistant score.");
        IRON_REPAIR_PERCENT = getFloat("more", "IRON_REPAIR_PERCENT", 0.25F, 0.0F, 10.0F,
                "Max-health fraction healed by iron repair.");
        LAUNCHING_POWER = getFloat("more", "LAUNCHING_POWER", 0.1F, 0.0F, 10.0F,
                "Upward velocity applied to hit targets per launching score.");
        LEAPING_POWER = getFloat("more", "LEAPING_POWER", 0.25F, 0.0F, 10.0F,
                "Jump velocity multiplier per extra leaping score.");
        LIGHTWIEGHT_FACTOR = getFloat("more", "LIGHTWIEGHT_FACTOR", 0.25F, 0.0F, 10.0F,
                "Fall-speed scaling per lightweight score.");
        localLightweightFactor = LIGHTWIEGHT_FACTOR;
        MAX_TELEPORT_ATTEMPTS = getInt("more", "MAX_TELEPORT_ATTEMPTS", 5, 1, 100,
                "Random teleport attempts for dodging or hydrophobia.");
        PHOTOSYNTHESIS_FREQUENCY = getInt("more", "PHOTOSYNTHESIS_FREQUENCY", 50, 1, 72000,
                "Ticks 8 photosynthetic organs in sunlight need to restore 1 hunger.");
        RUMINATION_TIME = getInt("more", "RUMINATION_TIME", 400, 1, 72000,
                "Ticks needed to chew one grass unit.");
        RUMINATION_GRASS_PER_SQUARE = getInt("more", "RUMINATION_GRASS_PER_SQUARE", 2, 1, 100,
                "Grass units obtained from one grazed block.");
        RUMINATION_SQUARES_PER_STOMACH = getInt("more", "RUMINATION_SQUARES_PER_STOMACH", 3, 1, 100,
                "Grass squares one rumen can store.");
        SHULKER_BULLET_TARGETING_RANGE = getInt("more", "SHULKER_BULLET_TARGETING_RANGE", 20, 1, 256,
                "Search range for shulker-bullet targets.");
        SWIMSPEED_FACTOR = getFloat("more", "SWIMSPEED_FACTOR", 1.0F, 0.0F, 10.0F,
                "Swim speed contributed by 8 swim-speed score.");
        WITHERED_DURATION_FACTOR = getFloat("more", "WITHERED_DURATION_FACTOR", 0.5F, 0.0F, 100.0F,
                "How strongly withered score shortens wither duration.");

        ARROW_DODGE_COOLDOWN = getInt("cooldown", "ARROW_DODGE_COOLDOWN", 200, 0, 72000,
                "Projectile-dodge cooldown in ticks.");
        DRAGON_BOMB_COOLDOWN = getInt("cooldown", "DRAGON_BOMB_COOLDOWN", 200, 0, 72000,
                "Dragon-bomb cooldown in ticks.");
        DRAGON_BREATH_COOLDOWN = getInt("cooldown", "DRAGON_BREATH_COOLDOWN", 200, 0, 72000,
                "Dragon-breath cooldown in ticks.");
        EXPLOSION_COOLDOWN = getInt("cooldown", "EXPLOSION_COOLDOWN", 200, 0, 72000,
                "Creepy explosion cooldown in ticks.");
        FORCEFUL_SPIT_COOLDOWN = getInt("cooldown", "FORCEFUL_SPIT_COOLDOWN", 20, 0, 72000,
                "Forceful-spit cooldown in ticks.");
        GHASTLY_COOLDOWN = getInt("cooldown", "GHASTLY_COOLDOWN", 60, 0, 72000,
                "Ghast fireball cooldown in ticks.");
        IRON_REPAIR_COOLDOWN = getInt("cooldown", "IRON_REPAIR_COOLDOWN", 1200, 0, 72000,
                "Iron-repair cooldown in ticks.");
        PYROMANCY_COOLDOWN = getInt("cooldown", "PYROMANCY_COOLDOWN", 78, 0, 72000,
                "Pyromancy cooldown in ticks.");
        SHULKER_BULLET_COOLDOWN = getInt("cooldown", "SHULKER_BULLET_COOLDOWN", 100, 0, 72000,
                "Shulker-bullet cooldown in ticks.");
        SILK_COOLDOWN = getInt("cooldown", "SILK_COOLDOWN", 20, 0, 72000,
                "Silk-production cooldown in ticks.");
        VENOM_COOLDOWN = getInt("cooldown", "VENOM_COOLDOWN", 40, 0, 72000,
                "Venom-on-hit cooldown in ticks.");

        if (configuration.hasChanged()) {
            configuration.save();
        }
    }

    public static String getDefaultChestCavityId() {
        return DEFAULT_CHEST_CAVITY;
    }

    /**
     * Applies server movement coefficients on the client so gravity and buoyancy match.
     *
     * @param lightweightFactor server {@code LIGHTWIEGHT_FACTOR}
     * @param buoyancyLift server {@code BUOYANCY_LIFT}
     */
    public static void applyServerMovementConfig(float lightweightFactor, float buoyancyLift) {
        LIGHTWIEGHT_FACTOR = lightweightFactor;
        BUOYANCY_LIFT = buoyancyLift;
    }

    /**
     * Restores file-loaded movement coefficients after leaving a remote server.
     */
    public static void restoreLocalMovementConfig() {
        LIGHTWIEGHT_FACTOR = localLightweightFactor;
        BUOYANCY_LIFT = localBuoyancyLift;
    }

    private static int getInt(String category, String name, int defaultValue, int minValue, int maxValue, String comment) {
        int value = configuration.getInt(name, category, defaultValue, minValue, maxValue, comment);
        return Math.max(minValue, Math.min(maxValue, value));
    }

    private static float getFloat(String category, String name, float defaultValue, float minValue, float maxValue, String comment) {
        float value = configuration.getFloat(name, category, defaultValue, minValue, maxValue, comment);
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return defaultValue;
        }
        return Math.max(minValue, Math.min(maxValue, value));
    }
}
