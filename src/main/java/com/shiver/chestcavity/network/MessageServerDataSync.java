package com.shiver.chestcavity.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * 用于将服务端胸腔类型、实体分配、分数显示名与自定义能力轮盘配置同步至客户端的网络消息。
 */
public class MessageServerDataSync implements IMessage {

    private NBTTagCompound syncData = new NBTTagCompound();

    public MessageServerDataSync() {
    }

    public MessageServerDataSync(NBTTagCompound syncData) {
        this.syncData = syncData == null ? new NBTTagCompound() : syncData.copy();
    }

    public NBTTagCompound getSyncData() {
        return syncData;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        NBTTagCompound tag = ByteBufUtils.readTag(buf);
        syncData = tag == null ? new NBTTagCompound() : tag;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeTag(buf, syncData);
    }

    public static class Handler implements IMessageHandler<MessageServerDataSync, IMessage> {

        @Override
        public IMessage onMessage(MessageServerDataSync message, MessageContext ctx) {
            if (ChestCavityNetwork.isClient(ctx)) {
                ChestCavityNetwork.handleClientServerDataSync(message);
            }
            return null;
        }
    }
}
