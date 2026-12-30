package net.drgmes.dwm.network.server;

import dev.architectury.networking.NetworkManager;
import net.drgmes.dwm.DWM;
import net.drgmes.dwm.common.tardis.TardisStateManager;
import net.drgmes.dwm.common.tardis.systems.TardisSystemFlight;
import net.drgmes.dwm.common.tardis.systems.TardisSystemResearch;
import net.drgmes.dwm.common.tardis.systems.flight.TardisFlightHistoryEntry;
import net.drgmes.dwm.network.IPacket;
import net.drgmes.dwm.utils.helpers.DimensionHelper;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public record TardisConsoleUnitMonitorHistoryApplyPacket(
    String tardisId,
    TardisFlightHistoryEntry historyEntry
) implements IPacket {
    public static final Identifier ID = DWM.getIdentifier("tardis_console_unit_monitor_history_apply");
    public static final Id<TardisConsoleUnitMonitorHistoryApplyPacket> PACKET_ID = new Id<>(ID);

    public static final PacketCodec<PacketByteBuf, TardisConsoleUnitMonitorHistoryApplyPacket> PACKET_CODEC = PacketCodec.tuple(
        PacketCodecs.STRING, TardisConsoleUnitMonitorHistoryApplyPacket::tardisId,
        TardisFlightHistoryEntry.PACKET_CODEC, TardisConsoleUnitMonitorHistoryApplyPacket::historyEntry,
        TardisConsoleUnitMonitorHistoryApplyPacket::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return PACKET_ID;
    }

    public static void handle(TardisConsoleUnitMonitorHistoryApplyPacket payload, NetworkManager.PacketContext context) {
        context.queue(() -> {
            PlayerEntity player = context.getPlayer();
            ServerWorld tardisWorld = DimensionHelper.getModWorld(payload.tardisId, player.getServer());

            TardisStateManager.get(tardisWorld).ifPresent((tardis) -> {
                if (!tardis.checkAccess(player, true, false)) {
                    player.sendMessage(DWM.TEXTS.TARDIS_NOT_ALLOWED, true);
                    return;
                }

                TardisSystemFlight flightSystem = tardis.getSystem(TardisSystemFlight.class);

                if (!flightSystem.isEnabled()) {
                    player.sendMessage(DWM.TEXTS.FLIGHT_SYSTEM_NOT_INSTALLED, true);
                    return;
                }

                if (flightSystem.inProgress()) {
                    player.sendMessage(DWM.TEXTS.TARDIS_MUST_BE_LANDED, true);
                    return;
                }

                // The client only names an entry; what it is comes from the history the server recorded, and it has to pass
                // the same checks as a destination picked on the console or the map (a dimension the TARDIS can be set to,
                // inside that world's border).
                TardisFlightHistoryEntry entry = payload.historyEntry;
                if (!flightSystem.hasHistoryEntry(entry)) {
                    player.sendMessage(Text.translatable("message.dwm.tardis.map_destination.unavailable"), true);
                    return;
                }

                ServerWorld destinationWorld = DimensionHelper.getWorld(entry.dimension(), player.getServer());
                boolean available = destinationWorld != null
                    && tardis.getSystem(TardisSystemResearch.class).getAvailableDimensions().contains(entry.dimension())
                    && destinationWorld.getWorldBorder().contains(entry.blockPos());

                if (!available) {
                    player.sendMessage(Text.translatable("message.dwm.tardis.map_destination.unavailable"), true);
                    return;
                }

                player.sendMessage(DWM.TEXTS.MONITOR_HISTORY_LOADED, true);
                tardis.setDestinationDimension(entry.dimension());
                tardis.setDestinationPosition(entry.blockPos());
                tardis.setDestinationFacing(entry.facing());
                tardis.markConsoleTilesUpdated();
            });
        });
    }
}
