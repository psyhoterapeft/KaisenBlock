package com.cursedtech.client.render;

import com.cursedtech.client.ClientUtil;

import com.cursedtech.CursedTech;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import java.util.Locale;

public final class RenderDiagnostics {
    public enum Stage { FX, WORLD }
    private static final GpuTimer[] timers={new GpuTimer(),new GpuTimer()};
    private static final double[] cpu={0,0},gpu={-1,-1};
    private static final RenderBudget.Window[] cpuSamples={new RenderBudget.Window(),new RenderBudget.Window()};
    private static final RenderBudget.Window[] gpuSamples={new RenderBudget.Window(),new RenderBudget.Window()};
    private static final long[] lastQuery={0,0};
    private static final RenderBudget.Window frameTimes=new RenderBudget.Window();
    private static final String[] lines=new String[9];
    private static final String[] displayed = new String[9];
    private static long lastRefresh;
    private static int visible,reduced,culled,projectiles;
    private static boolean enabled,gpuFailed;
    private static int lights,warps,volumes,particles,pixels,totalPixels,bloomPixels,bloomTotal;
    private static long lastLog;
    private RenderDiagnostics(){}
    public static boolean toggle(){
        enabled=!enabled;
        if(!enabled)close();
        return enabled;
    }
    public static void close(){
        for(GpuTimer timer:timers)timer.close();
        java.util.Arrays.fill(cpu,0);java.util.Arrays.fill(gpu,-1);
        for(var samples:cpuSamples)samples.clear();
        for(var samples:gpuSamples)samples.clear();
        java.util.Arrays.fill(lastQuery,0);
        gpuFailed=false;lastLog=lastRefresh=0;
        frameTimes.clear();
        resetCounters();
    }
    public static void startFrame(){
        long dt=RenderBudget.beginFrame(System.nanoTime(),RenderQuality.adaptive());
        // Event-to-event intervals include actual stalls; unlike adaptation, do not censor slow frames.
        if(enabled && dt>0)frameTimes.record(dt/1e6);
        resetCounters();
    }
    private static void resetCounters(){
        lights=warps=volumes=particles=pixels=totalPixels=bloomPixels=bloomTotal=0;
        visible=reduced=culled=projectiles=0;
    }
    public static void geometry(int drawn,int lod,int skipped,int deferred){
        visible=drawn;reduced=lod;culled=skipped;projectiles=deferred;
    }
    public static void post(int l,int w,int v,int area,int full){lights=l;warps=w;volumes=v;pixels=area;totalPixels=full;}
    public static void particles(int count){particles=count;}
    public static void bloom(int area,int full){bloomPixels=area;bloomTotal=full;}
    private static long percent(int area,int full){return full<=0?0:Math.round(100.0*area/full);}
    public static void measure(Stage stage,Runnable draw){
        if(!enabled){draw.run();return;}
        int i=stage.ordinal();boolean started=false;
        if(!gpuFailed)try{started=timers[i].begin();}catch(RuntimeException|LinkageError e){gpuFailed=true;}
        long start=System.nanoTime();
        try{draw.run();}
        finally{
            cpu[i]=(System.nanoTime()-start)/1e6;
            cpuSamples[i].record(cpu[i]);
            if(started)try{timers[i].end();}catch(RuntimeException|LinkageError e){gpuFailed=true;}
            if(!gpuFailed)try{
                gpu[i]=timers[i].poll();
                // poll() may return the same delayed result for several frames. Count it once.
                if(lastQuery[i]!=timers[i].sampleId()){
                    lastQuery[i]=timers[i].sampleId();
                    gpuSamples[i].record(gpu[i]);
                }
            }catch(RuntimeException|LinkageError e){gpuFailed=true;}
        }
    }
    private static String gpuText(double value){
        return value<0||gpuFailed?"n/a":String.format(Locale.ROOT,"%.2f",value);
    }
    private static void refresh(){
        lines[0]="KaisenBlock / "+RenderQuality.current()+" | LOD "+Math.round(100*RenderBudget.detail())+"%";
        for(int i=0;i<2;i++){
            String label=i==0?"FX":"Post";
            lines[1+i]=String.format(Locale.ROOT,"%s CPU %.2f / GPU %s ms",label,cpu[i],gpuText(gpu[i]));
            lines[3+i]=String.format(Locale.ROOT,"%s p95 CPU %.2f / GPU %s ms",label,cpuSamples[i].p95(),gpuText(gpuSamples[i].p95()));
        }
        lines[5]="FX "+visible+" | LOD "+reduced+" | Culled "+culled+" | Deferred "+projectiles;
        lines[6]="L/W/V "+lights+"/"+warps+"/"+volumes+" | Particles "+particles+
            " | Post "+percent(pixels,totalPixels)+"% | Bloom "+percent(bloomPixels,bloomTotal)+"%";
        double low=frameTimes.onePercentLow();
        lines[7]=frameTimes.size()==0 ? "Frame FPS n/a" : String.format(Locale.ROOT,
            "Frame FPS %.1f | 1%% low %s | n %d",frameTimes.fps(),
            low<0?"n/a":String.format(Locale.ROOT,"%.1f",low),frameTimes.size());
        lines[8]=frameTimes.size()==0 ? "Frame p95/p99 n/a" : String.format(Locale.ROOT,
            "Frame p95 %.2f / p99 %.2f ms",frameTimes.p95(),frameTimes.p99());
    }
    private static String tr(String key, Object... args) {
        return Text.translatable("gui.cursedtech.diagnostics." + key, args).getString();
    }

    private static String displayedTime(double value) {
        return value < 0 ? tr("not_available") : String.format(Locale.ROOT, "%.2f", value);
    }

    private static void refreshLabels() {
        displayed[0] = tr("header", RenderQuality.current().label(), Math.round(100 * RenderBudget.detail()));
        for (int i = 0; i < 2; i++) {
            String stage = tr(i == 0 ? "effects" : "post");
            displayed[1 + i] = tr("time", stage, displayedTime(cpu[i]),
                displayedTime(gpuFailed ? -1 : gpu[i]));
            displayed[3 + i] = tr("time_p95", stage, displayedTime(cpuSamples[i].p95()),
                displayedTime(gpuFailed ? -1 : gpuSamples[i].p95()));
        }
        displayed[5] = tr("geometry", visible, reduced, culled, projectiles);
        displayed[6] = tr("resources", lights, warps, volumes, particles,
            percent(pixels, totalPixels), percent(bloomPixels, bloomTotal));
        double low = frameTimes.onePercentLow();
        displayed[7] = tr("fps", frameTimes.size() == 0 ? tr("not_available") : String.format(Locale.ROOT, "%.1f", frameTimes.fps()),
            low < 0 ? tr("not_available") : String.format(Locale.ROOT, "%.1f", low), frameTimes.size());
        displayed[8] = tr("frame_times",
            frameTimes.size() == 0 ? tr("not_available") : displayedTime(frameTimes.p95()),
            frameTimes.size() == 0 ? tr("not_available") : displayedTime(frameTimes.p99()));
    }

    public static void hud(DrawContext ctx,RenderTickCounter tick){
        if(!enabled)return;
        var client=MinecraftClient.getInstance();
        if(client.world==null||client.options.hudHidden)return;
        long now=System.nanoTime();
        if(lastRefresh==0||now-lastRefresh>=250_000_000L){
            lastRefresh=now;
            refresh();
            refreshLabels();
        }
        int y=8;
        for (String line : displayed) {
            int room = Math.max(0, ctx.getScaledWindowWidth() - 13);
            if (client.textRenderer.getWidth(line) > room) {
                line = client.textRenderer.trimToWidth(line, Math.max(0, room - client.textRenderer.getWidth("…"))) + "…";
            }
            int x = Math.max(4, ctx.getScaledWindowWidth() - client.textRenderer.getWidth(line) - 8);
            ClientUtil.fill(ctx, x - 3, y - 2, ctx.getScaledWindowWidth() - 5, y + 10, 0x99000000);
            ctx.drawTextWithShadow(client.textRenderer, line, x, y, 0xFFFFFF);
            y += 12;
        }
        if(lastLog==0||now-lastLog>2_000_000_000L){lastLog=now;CursedTech.LOGGER.info("Render diagnostics: {}",String.join(" | ",lines));}
    }
}
