package com.cursedtech.client;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;

/** Health in actual HP, with an absorption stripe. */
public final class HealthBar {
    private HealthBar(){}
    public static void draw(DrawContext ctx,PlayerEntity player,int x,int y,int width){
        float hp=player.getHealth(),maximum=Math.max(1,player.getMaxHealth());
        int height=9;
        float percent=Math.max(0,Math.min(1,hp/maximum));
        int filled=Math.round((width-2)*percent);
        ClientUtil.fill(ctx,x,y,x+width,y+height,0xF0151119);
        if(filled>0){
            int color=percent>.55f?0xFFCE3654:percent>.25f?0xFFE36D38:0xFFFF3131;
            ClientUtil.gradient(ctx,x+1,y+1,x+1+filled,y+height-1,color,ClientUtil.mix(color,0x000000,.32f)|0xFF000000);
        }
        float extra=player.getAbsorptionAmount();
        if(extra>0){
            int gold=Math.max(1,Math.min(width-2,Math.round((width-2)*extra/maximum)));
            ClientUtil.fill(ctx,x+1,y+1,x+1+gold,y+2,0xFFFFD35E);
        }
        ClientUtil.border(ctx,x,y,width,height,0xFF3A2430);
        var font=MinecraftClient.getInstance().textRenderer;
        String label=Math.round(hp)+"/"+Math.round(maximum)+(extra>0?" +"+Math.round(extra):"");
        ctx.drawCenteredTextWithShadow(font,label,x+width/2,y+1,0xFFFFFFFF);
    }
}
