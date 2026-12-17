package com.shiver.chestcavity.organ;

/**
 * Pure organ-score formulas used by runtime controllers and unit tests.
 */
public final class OrganFormulas {

    public static final int MAX_AIR = 300;
    public static final int LAND_AIR_GAIN = 4;
    public static final float BUOYANT_EXHALE_AIR_COST = 4.5F;

    private OrganFormulas() {
    }

    public static int digestedHunger(float digestion, int food) {
        if (digestion == 1.0F) {
            return food;
        }
        if (digestion < 0.0F) {
            return 1;
        }
        return Math.max((int) (food * digestion), 1);
    }

    public static int nauseaTicks(float digestion, int food) {
        if (digestion >= 0.0F) {
            return 0;
        }
        return (int) (-food * digestion * 400.0F);
    }

    public static float digestedSaturation(float nutrition, float saturation) {
        if (nutrition < 0.0F) {
            return 0.0F;
        }
        return saturation * nutrition / 4.0F;
    }

    /**
     * Saturation modifier for {@code FoodStats.addStats(int, float)} that keeps saturation
     * gain independent of digestion, matching the original Chest Cavity formula.
     */
    public static float saturationModifierForAddStats(float nutrition, float vanillaSaturationModifier,
                                                     int vanillaFood, int hungerGain) {
        if (hungerGain <= 0) {
            return 0.0F;
        }
        return digestedSaturation(nutrition, vanillaSaturationModifier) * vanillaFood / hungerGain;
    }

    public static int hungerTicks(float nutrition, float saturation) {
        if (nutrition >= 0.0F) {
            return 0;
        }
        return (int) (-saturation * nutrition * 800.0F);
    }

    public static float applyEnduranceExhaustion(float exhaustion, float enduranceDiff) {
        if (exhaustion != exhaustion) {
            return 0.0F;
        }
        if (enduranceDiff == 0.0F) {
            return exhaustion;
        }
        if (enduranceDiff > 0.0F) {
            return exhaustion / (1.0F + enduranceDiff / 2.0F);
        }
        return exhaustion * (1.0F - enduranceDiff / 2.0F);
    }

    public static double applyLightweightToGravity(double gravity, float lightweightDiff, float factor) {
        if (lightweightDiff > 0.0F) {
            return gravity / (1.0D + lightweightDiff * factor);
        }
        return gravity * (1.0D - lightweightDiff * factor);
    }

    public static double buoyancyLift(float buoyancyDiff, float airRatio, float liftFactor) {
        return buoyancyDiff * Math.max(0.0F, airRatio) * liftFactor;
    }

    public static double applyOrgansToFallDistance(double heightDifference, float lightweightDiff,
                                                   float lightweightFactor, double buoyancyLift) {
        double approxEffectiveGravity = applyLightweightToGravity(1.0D, lightweightDiff, lightweightFactor)
                - (buoyancyLift / 0.08D);
        return heightDifference * (((approxEffectiveGravity - 1.0D) * 4.0D / 3.0D) + 1.0D);
    }

    public static MetabolismTick applySpleenMetabolism(int foodTimer, float metabolismDiff, float remainder) {
        if (metabolismDiff == 0.0F) {
            return new MetabolismTick(foodTimer, remainder);
        }

        float nextRemainder = remainder;
        int nextTimer = foodTimer;
        if (metabolismDiff > 0.0F) {
            nextRemainder += metabolismDiff;
            nextTimer += (int) nextRemainder;
        } else {
            nextRemainder += 1.0F - 1.0F / ((-metabolismDiff) + 1.0F);
            nextTimer -= (int) nextRemainder;
        }
        nextRemainder = nextRemainder % 1.0F;
        return new MetabolismTick(nextTimer, nextRemainder);
    }

    public static BreathTick applyBreathInWater(int oldAir, int vanillaNewAir, float capacity, float waterBreath,
                                                boolean sprinting, float remainder, int maxAir) {
        float airLoss = 1.0F;
        float effectiveWaterBreath = sprinting ? waterBreath / 4.0F : waterBreath;
        if (effectiveWaterBreath > 0.0F) {
            airLoss += -2.0F * effectiveWaterBreath;
        }

        if (airLoss > 0.0F) {
            if (oldAir == vanillaNewAir) {
                return new BreathTick(oldAir, remainder, false);
            }
            airLoss *= (oldAir - vanillaNewAir);
            if (airLoss > 0.0F) {
                float lungRatio = capacity > 0.0F ? Math.min(2.0F / capacity, 20.0F) : 20.0F;
                airLoss = (airLoss * lungRatio) + remainder;
            } else {
                return new BreathTick(oldAir, remainder, false);
            }
        } else {
            if (oldAir >= maxAir) {
                return new BreathTick(maxAir, 0.0F, false);
            }
            if (airLoss == 0.0F) {
                return new BreathTick(oldAir, remainder, false);
            }
            airLoss += remainder;
        }

        int wholeLoss = (int) airLoss;
        float nextRemainder = airLoss - wholeLoss;
        int airResult = Math.min(oldAir - wholeLoss, maxAir);
        if (airResult >= maxAir && airLoss < 0.0F) {
            nextRemainder = 0.0F;
        }
        boolean drown = false;
        if (airResult <= -20) {
            airResult = 0;
            nextRemainder = 0.0F;
            drown = true;
        }
        return new BreathTick(airResult, nextRemainder, drown);
    }

    public static BreathTick applyBreathOnLand(int currentAir, int airGain, float recovery, float capacity, float waterBreath,
                                               boolean sprinting, boolean wet, boolean waterBreathing,
                                               boolean respirationCancels, float remainder, int maxAir) {
        float airLoss = waterBreathing ? 0.0F : 1.0F;
        float breath = sprinting ? recovery / 4.0F : recovery;
        if (wet) {
            breath += waterBreath / 4.0F;
        }
        if (breath > 0.0F) {
            airLoss += (-airGain * breath / 2.0F);
        }

        if (airLoss > 0.0F) {
            if (respirationCancels) {
                return new BreathTick(currentAir, remainder, false);
            }
            float breathRatio = capacity > 0.0F ? Math.min(2.0F / capacity, 20.0F) : 20.0F;
            airLoss = (airLoss * breathRatio) + remainder;
        } else {
            if (currentAir >= maxAir) {
                return new BreathTick(maxAir, 0.0F, false);
            }
            if (airLoss == 0.0F) {
                return new BreathTick(currentAir, remainder, false);
            }
            airLoss += remainder;
        }

        int wholeLoss = (int) airLoss;
        float nextRemainder = airLoss - wholeLoss;
        int airResult = Math.min(currentAir - wholeLoss, maxAir);
        if (airResult >= maxAir && airLoss < 0.0F) {
            nextRemainder = 0.0F;
        }
        boolean drown = false;
        if (airResult <= -20) {
            airResult = 0;
            nextRemainder = 0.0F;
            drown = true;
        }
        return new BreathTick(airResult, nextRemainder, drown);
    }

    public static AirLoss buoyantExhale(float breathRecovery, float remainder) {
        if (breathRecovery <= 0.0F) {
            return new AirLoss(0, Math.max(0.0F, remainder));
        }
        float safeRemainder = (Float.isNaN(remainder) || Float.isInfinite(remainder) || remainder < 0.0F)
                ? 0.0F
                : (remainder % 1.0F);
        float totalLoss = breathRecovery * BUOYANT_EXHALE_AIR_COST + safeRemainder;
        int wholeAir = (int) totalLoss;
        float nextRemainder = totalLoss - wholeAir;
        return new AirLoss(wholeAir, nextRemainder);
    }

    public static final class MetabolismTick {
        public final int foodTimer;
        public final float remainder;

        public MetabolismTick(int foodTimer, float remainder) {
            this.foodTimer = foodTimer;
            this.remainder = remainder;
        }
    }

    public static final class BreathTick {
        public final int air;
        public final float remainder;
        public final boolean drown;

        public BreathTick(int air, float remainder, boolean drown) {
            this.air = air;
            this.remainder = remainder;
            this.drown = drown;
        }
    }

    public static final class AirLoss {
        public final int wholeAir;
        public final float remainder;

        public AirLoss(int wholeAir, float remainder) {
            this.wholeAir = wholeAir;
            this.remainder = remainder;
        }
    }
}
