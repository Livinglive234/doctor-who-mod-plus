package net.drgmes.dwm.network.server;

import dev.architectury.networking.NetworkManager;
import net.drgmes.dwm.DWM;
import net.drgmes.dwm.common.tardis.TardisStateManager;
import net.drgmes.dwm.common.tardis.phone.TardisPhoneManager;
import net.drgmes.dwm.network.IPacket;
import net.drgmes.dwm.utils.helpers.TardisHelper;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public record TardisPhoneDialPacket(
    String targetTardisId
) implements IPacket {
    public static final Identifier ID = DWM.getIdentifier("tardis_phone_dial");
    public static final CustomPayload.Id<TardisPhoneDialPacket> PACKET_ID = new CustomPayload.Id<>(ID);

    public static final PacketCodec<PacketByteBuf, TardisPhoneDialPacket> PACKET_CODEC = PacketCodec.tuple(
        PacketCodecs.STRING, TardisPhoneDialPacket::targetTardisId,
        TardisPhoneDialPacket::new
    );

    private static final int DIAL_COOLDOWN_TICKS = 40;
    private static final Map<UUID, Integer> LAST_DIAL_TICK = new HashMap<>();

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return PACKET_ID;
    }

    public static void handle(TardisPhoneDialPacket payload, NetworkManager.PacketContext context) {
        context.queue(() -> {
            if (!(context.getPlayer() instanceof ServerPlayerEntity player)) return;
            if (!(player.getWorld() instanceof ServerWorld tardisWorld) || !TardisHelper.isTardisDimension(tardisWorld)) return;

            // Dialling is open to a guest in someone else's TARDIS (see TardisPhoneManager.startCall), so who may call is not
            // checked here, but what is asked for is: a limit on how often one player can dial, and a target that is a
            // valid id of a TARDIS the dial screen would have listed (a bad id used to reach Identifier.of and throw on the
            // server thread, and an unowned TARDIS has nobody to answer it).
            int now = player.getServer().getTicks();
            Integer last = LAST_DIAL_TICK.get(player.getUuid());
            if (last != null && now - last >= 0 && now - last < DIAL_COOLDOWN_TICKS) return;
            LAST_DIAL_TICK.put(player.getUuid(), now);

            if (Identifier.tryParse(DWM.MODID + ":" + payload.targetTardisId) == null) return;

            TardisStateManager.get(tardisWorld).ifPresent((tardis) -> {
                boolean callable = TardisPhoneManager.listCallableTardises(player.getServer(), tardis.getId()).stream()
                    .anyMatch((entry) -> entry.tardisId().equals(payload.targetTardisId));

                if (!callable) {
                    player.sendMessage(DWM.TEXTS.PHONE_UNREACHABLE, true);
                    return;
                }

                TardisPhoneManager.startCall(player.getServer(), tardis.getId(), payload.targetTardisId, player);
            });
        });
    }
}
