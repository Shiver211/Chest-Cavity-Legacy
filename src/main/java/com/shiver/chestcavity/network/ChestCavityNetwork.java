package com.shiver.chestcavity.network;

import com.shiver.chestcavity.ability.ActiveOrganAbilities;
import com.shiver.chestcavity.capability.ChestCavityData;
import com.shiver.chestcavity.capability.ChestCavityHelper;
import com.shiver.chestcavity.capability.IChestCavity;
import com.shiver.chestcavity.chest.organs.OrganManager;
import com.shiver.chestcavity.config.CCConfig;
import com.shiver.chestcavity.data.DataLoaders;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 负责胸腔系统的客户端与服务端网络同步。
 */
public final class ChestCavityNetwork {

    private static final String CHANNEL_NAME = com.shiver.chestcavity.Tags.MOD_ID;
    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL_NAME);
    private static final long HOTKEY_MIN_INTERVAL_NANOS = 50_000_000L;
    private static final Map<UUID, Long> LAST_HOTKEY_ACTIVATION = new ConcurrentHashMap<UUID, Long>();

    private static boolean registered;

    private ChestCavityNetwork() {
    }

    /**
     * 注册胸腔系统使用的网络消息类型。
     *
     * @return 始终返回 `true`，便于在调用链中直接使用。
     */
    public static synchronized boolean register() {
        if (!registered) {
            int id = 0;
            CHANNEL.registerMessage(MessageChestCavitySync.Handler.class, MessageChestCavitySync.class, id++, Side.CLIENT);
            CHANNEL.registerMessage(MessageHotkeyActivation.Handler.class, MessageHotkeyActivation.class, id++, Side.SERVER);
            CHANNEL.registerMessage(MessageOrganDataSync.Handler.class, MessageOrganDataSync.class, id++, Side.CLIENT);
            CHANNEL.registerMessage(MessageMovementConfigSync.Handler.class, MessageMovementConfigSync.class, id++, Side.CLIENT);
            CHANNEL.registerMessage(MessageServerDataSync.Handler.class, MessageServerDataSync.class, id, Side.CLIENT);
            registered = true;
        }
        return true;
    }

    /**
     * 向正在追踪该实体的客户端同步胸腔数据（旁观追踪者发送轻量摘要，拥有者本人发送完整数据）。
     *
     * @param entity 需要同步胸腔数据的实体。
     */
    public static void sendChestCavitySync(EntityLivingBase entity) {
        register();
        IChestCavity chestCavity = ChestCavityHelper.getOrNull(entity);
        if (chestCavity == null) {
            return;
        }

        NBTTagCompound trackingTag = chestCavity instanceof ChestCavityData
                ? ((ChestCavityData) chestCavity).serializeSummaryForTracking()
                : chestCavity.serializeNBT();
        CHANNEL.sendToAllTracking(new MessageChestCavitySync(entity.getEntityId(), trackingTag), entity);
        if (entity instanceof EntityPlayerMP) {
            CHANNEL.sendTo(new MessageChestCavitySync(entity.getEntityId(), chestCavity.serializeNBT()), (EntityPlayerMP) entity);
        }
    }

    /**
     * 仅向指定玩家发送某个实体的轻量胸腔摘要（用于 StartTracking 减少带宽消耗）。
     *
     * @param entity 需要同步胸腔数据的实体。
     * @param player 接收同步数据的玩家。
     */
    public static void sendChestCavitySummaryTo(EntityLivingBase entity, EntityPlayerMP player) {
        register();
        IChestCavity chestCavity = ChestCavityHelper.getOrNull(entity);
        if (chestCavity != null) {
            NBTTagCompound tag = chestCavity instanceof ChestCavityData
                    ? ((ChestCavityData) chestCavity).serializeSummaryForTracking()
                    : chestCavity.serializeNBT();
            CHANNEL.sendTo(new MessageChestCavitySync(entity.getEntityId(), tag), player);
        }
    }

    /**
     * 仅向指定玩家发送某个实体的胸腔数据。
     *
     * @param entity 需要同步胸腔数据的实体。
     * @param player 接收同步数据的玩家。
     */
    public static void sendChestCavitySyncTo(EntityLivingBase entity, EntityPlayerMP player) {
        register();
        IChestCavity chestCavity = ChestCavityHelper.getOrNull(entity);
        if (chestCavity != null) {
            CHANNEL.sendTo(new MessageChestCavitySync(entity.getEntityId(), chestCavity.serializeNBT()), player);
        }
    }

    /**
     * 向指定玩家发送完整的器官注册表数据。
     *
     * @param player 接收同步数据的玩家。
     * @param organData 要发送的器官数据。
     */
    public static void sendOrganDataSync(EntityPlayerMP player, NBTTagCompound organData) {
        register();
        CHANNEL.sendTo(new MessageOrganDataSync(organData), player);
    }

    /**
     * 向指定玩家发送当前服务器保存的器官注册表数据。
     *
     * @param player 接收同步数据的玩家。
     */
    public static void sendOrganDataSync(EntityPlayerMP player) {
        sendOrganDataSync(player, OrganManager.writeRegistryToNbt());
    }

    /**
     * 向指定玩家发送服务端的胸腔类型、实体分配、分数显示名及自定义能力轮盘数据。
     *
     * @param player 接收同步数据的玩家。
     */
    public static void sendServerDataSync(EntityPlayerMP player) {
        register();
        CHANNEL.sendTo(new MessageServerDataSync(DataLoaders.writeServerSyncData()), player);
    }

    /**
     * 向指定玩家发送参与双端运动计算的服务端配置。
     *
     * @param player 接收同步数据的玩家。
     */
    public static void sendMovementConfig(EntityPlayerMP player) {
        register();
        CHANNEL.sendTo(new MessageMovementConfigSync(CCConfig.LIGHTWIEGHT_FACTOR, CCConfig.BUOYANCY_LIFT), player);
    }

    /**
     * 向服务端发送一次快捷键能力激活请求。
     *
     * @param abilityId 要激活的能力标识。
     */
    public static void sendHotkeyActivation(String abilityId) {
        register();
        CHANNEL.sendToServer(new MessageHotkeyActivation(abilityId));
    }

    /**
     * 将胸腔同步消息分发给客户端代理。
     *
     * @param message 收到的胸腔同步消息。
     */
    static void handleClientChestCavitySync(MessageChestCavitySync message) {
        com.shiver.chestcavity.ChestCavityLegacy.PROXY.handleChestCavitySync(message);
    }

    /**
     * 将器官数据同步消息分发给客户端代理。
     *
     * @param message 收到的器官数据同步消息。
     */
    static void handleClientOrganDataSync(MessageOrganDataSync message) {
        com.shiver.chestcavity.ChestCavityLegacy.PROXY.handleOrganDataSync(message);
    }

    /**
     * 将运动配置同步消息分发给客户端代理。
     *
     * @param message 收到的运动配置同步消息。
     */
    static void handleClientMovementConfigSync(MessageMovementConfigSync message) {
        com.shiver.chestcavity.ChestCavityLegacy.PROXY.handleMovementConfigSync(message);
    }

    /**
     * 将服务端完整数据同步消息分发给客户端代理。
     *
     * @param message 收到的服务端数据同步消息。
     */
    static void handleClientServerDataSync(MessageServerDataSync message) {
        com.shiver.chestcavity.ChestCavityLegacy.PROXY.handleServerDataSync(message);
    }

    /**
     * 在服务端处理玩家发来的快捷键激活请求。
     *
     * @param player 发起请求的玩家。
     * @param abilityId 要激活的能力标识。
     */
    static void handleHotkeyActivation(EntityPlayerMP player, String abilityId) {
        if (player == null || !player.isEntityAlive() || player.isSpectator()
                || abilityId == null || abilityId.isEmpty()
                || abilityId.length() > MessageHotkeyActivation.MAX_ABILITY_ID_LENGTH) {
            return;
        }
        long now = System.nanoTime();
        Long previous = LAST_HOTKEY_ACTIVATION.get(player.getUniqueID());
        if (previous != null && now - previous < HOTKEY_MIN_INTERVAL_NANOS) {
            return;
        }
        LAST_HOTKEY_ACTIVATION.put(player.getUniqueID(), now);

        ChestCavityHelper.get(player).ifPresent(chestCavity -> {
            if (chestCavity instanceof ChestCavityData) {
                ChestCavityData data = (ChestCavityData) chestCavity;
                if (data.needsScoreRecalculation(DataLoaders.getDataVersion())) {
                    ChestCavityHelper.recalculateOrganScores(chestCavity);
                }
            } else {
                ChestCavityHelper.recalculateOrganScores(chestCavity);
            }
            ActiveOrganAbilities.activate(player, chestCavity, abilityId);
        });
    }

    /**
     * 玩家离线时清理热键限流记录，避免内存残留。
     *
     * @param playerId 离线玩家 UUID。
     */
    public static void clearPlayerRateLimit(UUID playerId) {
        if (playerId != null) {
            LAST_HOTKEY_ACTIVATION.remove(playerId);
        }
    }

    /**
     * 判断当前消息上下文是否位于客户端一侧。
     *
     * @param context 网络消息上下文。
     * @return `true` 表示消息正在客户端处理。
     */
    static boolean isClient(MessageContext context) {
        return context.side == Side.CLIENT;
    }
}
