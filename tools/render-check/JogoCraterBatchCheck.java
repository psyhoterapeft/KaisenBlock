package com.cursedtech.client.render;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import org.joml.Matrix4f;

/** Test the batch with an instrumented consumer: no client, GL context or GL calls. */
public final class JogoCraterBatchCheck {
    private static final class Sink implements VertexConsumer {
        int count, minZ, maxZ, resets;
        float z;
        Sink() { clear(); }
        void clear() { count=0; minZ=Integer.MAX_VALUE; maxZ=Integer.MIN_VALUE; resets=0; }
        public VertexConsumer vertex(float x,float y,float z) { this.z=z; return this; }
        public VertexConsumer color(int r,int g,int b,int a) {
            minZ=Math.min(minZ,(int)Math.floor(z));
            maxZ=Math.max(maxZ,(int)Math.floor(z));
            count++;
            return this;
        }
        public VertexConsumer texture(float u,float v) { throw new AssertionError(); }
        public VertexConsumer overlay(int u,int v) { throw new AssertionError(); }
        public VertexConsumer light(int u,int v) { throw new AssertionError(); }
        public VertexConsumer normal(float x,float y,float z) { throw new AssertionError(); }
    }

    private static void check(boolean ok,String message) { if (!ok) throw new AssertionError(message); }

    public static void main(String[] args) {
        Sink sink=new Sink();
        VertexConsumerProvider owner=layer->{sink.resets++; return sink;};
        VertexConsumerProvider separate=layer->{throw new AssertionError("foreign preview provider called");};
        JogoCraterBatch.Frame batch=new JogoCraterBatch.Frame(2);
        Matrix4f shared=new Matrix4f().translation(0,0,-12);
        check(!batch.offer(owner,shared,7,.32f,1,false),"queued before world");
        batch.begin(owner);
        check(!batch.offer(separate,shared,7,.32f,1,false),"queued foreign provider");
        check(batch.offer(owner,shared,7,.32f,0,false),"first visible boss lost");
        shared.translation(0,0,-30);
        check(batch.offer(owner,shared,14,.62f,.5f,true),"second visible boss lost");
        shared.translation(0,0,100);
        check(!batch.offer(owner,shared,22,.32f,.5f,false),"overflow should fall back to ordinary effect rendering");
        check(sink.count==0 && sink.resets==0,"switched layers mid-entity pass");
        batch.drain(null);
        check(sink.resets==1,"did not batch both bosses into one layer request");
        check(sink.count==104+248,"cold core and triggered detailed geometry must both be emitted");
        check(sink.minZ==-31 && sink.maxZ==-13,"queued head matrix was aliased");
        batch.drain(null);
        check(sink.resets==1,"duplicate draw at drain");
        check(!batch.offer(owner,shared,7,.32f,1,false),"queued after entity pass");
        batch.begin(owner);
        check(batch.offer(owner,shared,7,.32f,1,false),"capture before a skipped render stage");
        batch.begin(separate);
        batch.drain(null); // world or event sequence switched; stale vertices must be discarded.
        check(sink.resets==1,"previous scene leaked");
        VertexConsumerProvider failed=layer->{throw new IllegalStateException("simulated upload failure");};
        batch.begin(failed);
        check(batch.offer(failed,shared,7,.32f,1,false),"failed-provider test not queued");
        try {
            batch.drain(null);
            throw new AssertionError("upload exception swallowed");
        } catch (IllegalStateException expected) {
            check(!batch.offer(failed,shared,7,.32f,1,false),"exception left an open batch");
        }
        batch.begin(owner);
        check(batch.offer(owner,shared,7,.32f,1,false),"batch didn't recover next frame");
        batch.clear();
        batch.drain(null);
        check(sink.resets==1,"explicit clear did not close the submission window");
        System.out.println("JOGO_CRATER_BATCH_PASS one layer per frame, preserved head transforms, overflow and preview fallback");
    }
}
