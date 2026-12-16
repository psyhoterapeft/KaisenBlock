package com.cursedtech.client.render;

import com.cursedtech.client.fx.FxLayers;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import org.joml.Matrix4f;

/** Submit head effects after the opaque entity loop, without a layer switch for every boss. */
public final class JogoCraterBatch {
    private static final Frame FRAME = new Frame(32);
    private JogoCraterBatch() {}

    public static void register() {
        WorldRenderEvents.START.register(ctx -> FRAME.clear());
        WorldRenderEvents.BEFORE_ENTITIES.register(ctx -> FRAME.begin(ctx.consumers()));
        WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
            if (FRAME.count == 0) FRAME.clear();
            else FRAME.drain(FxLayers.SHADE);
        });
        WorldRenderEvents.END.register(ctx -> FRAME.clear());
    }

    static void emit(VertexConsumerProvider buffers, Matrix4f head, double time, float heat, float detail, boolean triggered) {
        if (!FRAME.offer(buffers, head, time, heat, detail, triggered)) {
            // Different render providers (including entity previews) and overflow keep the normal path.
            JogoVolcanics.crater(buffers.getBuffer(FxLayers.SHADE), head, time, heat, detail, triggered);
        }
    }

    static final class Frame {
        private final Slot[] slots;
        private VertexConsumerProvider owner;
        private int count;

        Frame(int capacity) {
            slots = new Slot[capacity];
            for (int i = 0; i < slots.length; i++) slots[i] = new Slot();
        }

        void begin(VertexConsumerProvider buffers) {
            clear();
            owner = buffers;
        }

        boolean offer(VertexConsumerProvider buffers, Matrix4f head, double time, float heat, float detail, boolean triggered) {
            if (owner == null || buffers != owner || count == slots.length) return false;
            Slot slot = slots[count++];
            // Copy because GeckoLib reuses its MatrixStack and the head capture.
            slot.head.set(head);
            slot.time = time;
            slot.heat = heat;
            slot.detail = detail;
            slot.triggered = triggered;
            return true;
        }

        void drain(RenderLayer layer) {
            try {
                if (owner == null || count == 0) return;
                var out = owner.getBuffer(layer);
                for (int i = 0; i < count; i++) {
                    Slot slot = slots[i];
                    JogoVolcanics.crater(out, slot.head, slot.time, slot.heat, slot.detail, slot.triggered);
                }
            } finally {
                clear();
            }
        }

        void clear() {
            owner = null;
            count = 0;
        }
    }

    private static final class Slot {
        final Matrix4f head = new Matrix4f();
        double time;
        float heat, detail;
        boolean triggered;
    }
}
