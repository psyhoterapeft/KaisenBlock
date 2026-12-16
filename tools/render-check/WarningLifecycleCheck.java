package com.cursedtech.client.fx;

import com.cursedtech.Fx;
import com.cursedtech.net.FxPayload;

/** Uses real client marker state and PLAY packets. No client window, shaders or display needed. */
public final class WarningLifecycleCheck {
    private static void require(boolean valid, String explanation) {
        if (!valid) throw new AssertionError(explanation);
    }

    private static FxPayload mark(int id, float elapsed) {
        return new FxPayload(Fx.ERUPTION_WARNING, 30, 75.08, 12, elapsed, 0, 0, 0xFF5A00, 3.5f, 30, id);
    }

    public static void main(String[] args) {
        DangerZones.clear();
        DangerZones.receive(mark(7, 0));
        for (int i = 0; i < 240; i++) DangerZones.tick();
        require(!DangerZones.isEmpty(), "client timeout erased a pending attack without server cancellation");
        DangerZones.remove(7);
        require(DangerZones.isEmpty(), "server REMOVE did not clear the pending attack");
        DangerZones.receive(mark(1, Float.NaN));
        require(DangerZones.isEmpty(), "non-finite marker age accepted");
        DangerZones.receive(mark(0, 0));
        DangerZones.receive(mark(1, 31));
        DangerZones.receive(mark(1, -2));
        require(DangerZones.isEmpty(), "malformed marker occupied a slot");
        for (int i = 1; i <= 32; i++) DangerZones.receive(mark(i, 0));
        DangerZones.receive(mark(8, 24)); // replay at full capacity must update the original id
        DangerZones.receive(mark(33, 0));
        for (int i = 1; i <= 32; i++) if (i != 8) DangerZones.remove(i);
        require(!DangerZones.isEmpty(), "replayed marker missing at capacity");
        DangerZones.remove(8);
        require(DangerZones.isEmpty(), "overflow accepted or replay duplicated an id");
        DangerZones.receive(new FxPayload(Fx.METEOR_WARNING, 0, 0, 0, 35, 0, 0, 0xFF6300, 6, 50, 5));
        require(!DangerZones.isEmpty(), "meteor not admitted");
        DangerZones.clear();
        require(DangerZones.isEmpty(), "world cleanup retained markers");
        System.out.println("WarningLifecycleCheck OK");
    }
}
