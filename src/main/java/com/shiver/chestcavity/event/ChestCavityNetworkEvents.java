package com.shiver.chestcavity.event;

import com.shiver.chestcavity.ChestCavityLegacy;
import com.shiver.chestcavity.Tags;
import com.shiver.chestcavity.capability.ChestCavityHelper;
import com.shiver.chestcavity.capability.IChestCavity;
import com.shiver.chestcavity.config.CCConfig;
import com.shiver.chestcavity.network.ChestCavityNetwork;
import com.shiver.chestcavity.organ.OrganLifecycleController;
import com.shiver.chestcavity.organ.OrganTickController;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 负责处理胸腔系统相关的网络会话与追踪事件（玩家登录同步、断开清理、追踪同步）。
 */
@Mod.EventBusSubscriber(modid = Tags.MOD_ID)
public final class ChestCavityNetworkEvents {

    private ChestCavityNetworkEvents() {
    }

    /**
     * 玩家登录后立即向客户端下发胸腔与器官注册表数据。
     *
     * @param event 玩家登录事件。
     */
    @SubscribeEvent
    public static void playerLoggedIn(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            ChestCavityNetwork.sendServerDataSync(player);
            ChestCavityNetwork.sendOrganDataSync(player);
            ChestCavityNetwork.sendMovementConfig(player);
            ChestCavityNetwork.sendChestCavitySyncTo(player, player);
        }
    }

    /**
     * 玩家重生完成后（客户端已重建玩家实体）同步胸腔数据与运动配置。
     *
     * @param event 玩家重生事件。
     */
    @SubscribeEvent
    public static void playerRespawn(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            OrganLifecycleController.deliverPendingRespawnReturns(player);
            ChestCavityNetwork.sendServerDataSync(player);
            ChestCavityNetwork.sendOrganDataSync(player);
            ChestCavityNetwork.sendMovementConfig(player);
            ChestCavityNetwork.sendChestCavitySyncTo(player, player);
        }
    }

    /**
     * 玩家跨维度切换完成后，断开旧维度水晶连接并重新同步胸腔数据与运动配置。
     *
     * @param event 玩家切换维度事件。
     */
    @SubscribeEvent
    public static void playerChangedDimension(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            IChestCavity chestCavity = ChestCavityHelper.getOrNull(player);
            if (chestCavity != null) {
                OrganTickController.disconnectCrystal(chestCavity);
            }
            ChestCavityNetwork.sendChestCavitySyncTo(player, player);
            ChestCavityNetwork.sendMovementConfig(player);
        }
    }

    /**
     * 玩家离线时清理服务端热键限流状态。
     *
     * @param event 玩家登出事件。
     */
    @SubscribeEvent
    public static void playerLoggedOut(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.player != null) {
            ChestCavityNetwork.clearPlayerRateLimit(event.player.getUniqueID());
        }
    }

    /**
     * 离开服务器后恢复本地运动配置并重置客户端轮盘状态，避免把上一服务器状态带到单人世界。
     *
     * @param event 客户端断开连接事件。
     */
    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public static void clientDisconnected(net.minecraftforge.fml.common.network.FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        CCConfig.restoreLocalMovementConfig();
        ChestCavityLegacy.PROXY.onClientDisconnected();
    }

    /**
     * 当玩家开始追踪实体时，同步目标实体的胸腔数据。
     *
     * @param event 开始追踪事件。
     */
    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getEntityPlayer() instanceof EntityPlayerMP && event.getTarget() instanceof EntityLivingBase) {
            ChestCavityNetwork.sendChestCavitySummaryTo((EntityLivingBase) event.getTarget(), (EntityPlayerMP) event.getEntityPlayer());
        }
    }
}

