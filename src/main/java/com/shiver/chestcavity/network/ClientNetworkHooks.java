package com.shiver.chestcavity.network;

import com.shiver.chestcavity.capability.ChestCavityData;
import com.shiver.chestcavity.capability.ChestCavityHelper;
import com.shiver.chestcavity.capability.IChestCavity;
import com.shiver.chestcavity.chest.organs.OrganManager;
import com.shiver.chestcavity.config.CCConfig;
import com.shiver.chestcavity.data.DataLoaders;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 仅客户端使用的网络消息处理钩子。
 */
@SideOnly(Side.CLIENT)
public final class ClientNetworkHooks {

    private ClientNetworkHooks() {
    }

    /**
     * 在客户端主线程中应用实体胸腔数据同步。
     *
     * @param message 服务端发来的胸腔同步消息。
     */
    public static void handleChestCavitySync(MessageChestCavitySync message) {
        Minecraft minecraft = Minecraft.getMinecraft();
        minecraft.addScheduledTask(() -> {
            if (minecraft.world == null) {
                return;
            }

            Entity entity = minecraft.world.getEntityByID(message.getEntityId());
            IChestCavity chestCavity = ChestCavityHelper.getOrNull(entity);
            if (chestCavity instanceof ChestCavityData) {
                ((ChestCavityData) chestCavity).deserializeFromSync(message.getData());
            } else if (chestCavity != null) {
                chestCavity.deserializeNBT(message.getData());
            }
        });
    }

    /**
     * 在客户端主线程中刷新器官注册表数据。
     *
     * @param message 服务端发来的器官数据同步消息。
     */
    public static void handleOrganDataSync(MessageOrganDataSync message) {
        Minecraft minecraft = Minecraft.getMinecraft();
        NBTTagCompound organData = message.getOrganData().copy();
        minecraft.addScheduledTask(() -> OrganManager.readRegistryFromNbt(organData));
    }

    /**
     * 在客户端主线程中套用服务端运动配置。
     *
     * @param message 服务端发来的运动配置同步消息。
     */
    public static void handleMovementConfigSync(MessageMovementConfigSync message) {
        float lightweightFactor = message.getLightweightFactor();
        float buoyancyLift = message.getBuoyancyLift();
        Minecraft.getMinecraft().addScheduledTask(() ->
                CCConfig.applyServerMovementConfig(lightweightFactor, buoyancyLift));
    }

    /**
     * 在客户端主线程中应用服务端胸腔类型、实体分配、分数显示名及能力轮盘配置。
     *
     * @param message 服务端数据同步消息。
     */
    public static void handleServerDataSync(MessageServerDataSync message) {
        NBTTagCompound syncData = message.getSyncData().copy();
        Minecraft.getMinecraft().addScheduledTask(() -> DataLoaders.readServerSyncData(syncData));
    }
}
