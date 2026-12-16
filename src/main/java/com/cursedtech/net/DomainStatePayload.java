package com.cursedtech.net;

import com.cursedtech.CursedTech;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

import java.util.ArrayList;
import java.util.List;

/** Full list of active domains in the receiver's world, with the receiver's trapped flag; exempt = barriers don't apply to the receiver. */
public record DomainStatePayload(List<Entry> domains, boolean exempt,boolean movementLocked) implements CustomPayload {
    public record Entry(int id, double x, double y, double z, float radius, int type, boolean trapped, float hp,
                        boolean barrier, int remaining, int duration) {
        public Entry(int id,double x,double y,double z,float radius,int type,boolean trapped,float hp) {
            this(id,x,y,z,radius,type,trapped,hp,true,0,1);
        }
    }

    public static final CustomPayload.Id<DomainStatePayload> ID = new CustomPayload.Id<>(CursedTech.id("domains"));
    public static final PacketCodec<RegistryByteBuf, DomainStatePayload> CODEC = PacketCodec.of(DomainStatePayload::write, DomainStatePayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeVarInt(domains.size());
        for (Entry e : domains) {
            buf.writeVarInt(e.id());
            buf.writeDouble(e.x());
            buf.writeDouble(e.y());
            buf.writeDouble(e.z());
            buf.writeFloat(e.radius());
            buf.writeVarInt(e.type());
            buf.writeBoolean(e.trapped());
            buf.writeFloat(e.hp());
        }
        buf.writeBoolean(exempt);
        buf.writeBoolean(movementLocked);
        // Optional tail extension: older clients can ignore it; newer clients default old entries to CLOSED.
        buf.writeVarInt(domains.size());
        for (Entry e : domains) {
            buf.writeBoolean(e.barrier());
            buf.writeVarInt(e.remaining());
            buf.writeVarInt(e.duration());
        }
    }

    private static DomainStatePayload read(RegistryByteBuf buf) {
        int n = buf.readVarInt();
        List<Entry> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(new Entry(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(),
                buf.readVarInt(), buf.readBoolean(), buf.readFloat()));
        }
        boolean exempt = buf.readBoolean();
        boolean movementLocked = buf.isReadable() && buf.readBoolean();
        if (buf.isReadable()) {
            int metadata = buf.readVarInt();
            if (metadata != n) throw new IllegalArgumentException("Domain metadata count mismatch");
            for (int i = 0; i < metadata; i++) {
                Entry old = list.get(i);
                boolean barrier = buf.readBoolean();
                int remaining = Math.max(0, Math.min(12000, buf.readVarInt()));
                int duration = Math.max(1, Math.min(12000, buf.readVarInt()));
                list.set(i, new Entry(old.id(),old.x(),old.y(),old.z(),old.radius(),old.type(),
                    old.trapped(),old.hp(),barrier,remaining,duration));
            }
        }
        return new DomainStatePayload(list, exempt, movementLocked);
    }

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
