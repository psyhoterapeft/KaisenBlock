package com.cursedtech.combat;

/** Shared deterministic health, cooldown and damage policy (ticks at 20 TPS). */
public final class PvpBalance {
    public static final float BASE_HP=120, YUJI_HP=140;
    public static final int WINDOW_TICKS=20;
    private PvpBalance(){}
    public static float health(String character){return "yuji".equals(character)?YUJI_HP:BASE_HP;}
    public static int cooldown(String id,int old){
        int minimum=switch(id){
            case "blue","red" -> 200;
            case "purple" -> 900;
            case "blink","divergent_fist" -> 80;
            case "void_domain","void_fast","shrine","garden","sword_domain" -> 2400;
            case "dismantle" -> 65;
            case "cleave","combo" -> 160;
            case "fuga" -> 640;
            case "world_slash" -> 1200;
            case "divine_dogs" -> 800;
            case "nue" -> 680;
            case "shadow_dive" -> 180;
            case "black_flash" -> 115;
            case "dash" -> 60;
            case "yuta_slash" -> 70;
            case "rika_summon" -> 1120;
            case "rika_beam" -> 360;
            case "reverse_heal" -> 280;
            default -> old;
        };
        return Math.max(minimum,old);
    }
    public static int maximumCooldown(int ticks){return (int)Math.ceil(ticks*1.35);}
    public static int recovery(String id,int ticks){
        return Math.max(ticks,switch(id){
            case "blink","dash","shadow_dive" -> 8;
            case "dismantle" -> 15;
            case "cleave" -> 13;
            case "rika_beam" -> 25;
            case "yuta_slash" -> 17;
            case "reverse_heal" -> 22;
            case "world_slash" -> 19;
            default -> 12;
        });
    }
    public static float damage(float amount,float hp,int kind){
        if(!Float.isFinite(amount)||!Float.isFinite(hp)||amount<=0||hp<=0)return 0;
        float multiplier=switch(kind){case 0 -> .80f;case 1 -> .70f;case 2 -> .65f;case 3 -> .50f;default -> .65f;};
        return Math.min(amount*multiplier,hp*(kind==3?.04f:.18f));
    }
    /** Rolling 20 ticks; record actual damage after armor. No wall-clock or per-attacker bypass. */
    public static final class DamageWindow {
        private final long[] ticks=new long[WINDOW_TICKS];
        private final float[] damage=new float[WINDOW_TICKS];
        private long last=Long.MIN_VALUE;
        public void clear(){java.util.Arrays.fill(damage,0);last=Long.MIN_VALUE;}
        private void advance(long now){if(now<last)clear();last=now;}
        public float remaining(float hp,long now){
            advance(now);
            float total=0;
            for(int i=0;i<WINDOW_TICKS;i++)if(damage[i]>0&&now>=ticks[i]&&now-ticks[i]<WINDOW_TICKS)total+=damage[i];
            return Math.max(0,hp*.25f-total);
        }
        public void record(long now,float amount){
            if(!Float.isFinite(amount)||amount<=0)return;
            advance(now);int i=Math.floorMod(now,WINDOW_TICKS);
            if(ticks[i]!=now){ticks[i]=now;damage[i]=0;}
            damage[i]+=amount;
        }
    }
}
