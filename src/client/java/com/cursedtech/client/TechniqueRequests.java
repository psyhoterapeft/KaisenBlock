package com.cursedtech.client;

import com.cursedtech.net.CastPayload;
import com.cursedtech.net.TechniqueHoldPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** One monotonically increasing request sequence per connection, shared by both input modes. */
public final class TechniqueRequests {
    private static long sequence;
    private TechniqueRequests() {}
    public static long start(int slot) { return start(slot, false); }
    public static long start(int slot, boolean maximumOutput) {
        if (!ClientPlayNetworking.canSend(TechniqueHoldPayload.ID) || sequence == Long.MAX_VALUE) return 0;
        long id = ++sequence;
        ClientPlayNetworking.send(new TechniqueHoldPayload(TechniqueHoldPayload.START, slot, id, maximumOutput));
        return id;
    }
    public static void finish(int action, int slot, long id) { finish(action, slot, id, false); }
    public static void finish(int action, int slot, long id, boolean maximumOutput) {
        if (id > 0 && ClientPlayNetworking.canSend(TechniqueHoldPayload.ID))
            ClientPlayNetworking.send(new TechniqueHoldPayload(action, slot, id, maximumOutput));
    }
    public static void cast(int slot) {
        if (ClientPlayNetworking.canSend(CastPayload.ID)) ClientPlayNetworking.send(new CastPayload(slot));
    }
    public static void reset() { sequence = 0; }
}
