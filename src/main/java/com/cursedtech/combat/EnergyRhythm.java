package com.cursedtech.combat;

/** Session-local combat economy. Durations are server ticks. */
public final class EnergyRhythm {
    public static final int COMBAT_TICKS=80, SPEND_TICKS=20;
    private int combat,spend;
    private float previous;
    private boolean sampled;
    public void activity(){combat=COMBAT_TICKS;}
    public static boolean canPay(float balance,float amount){
        return Float.isFinite(balance)&&Float.isFinite(amount)&&amount>=0&&balance>=amount;
    }
    /** Return a reservation to the live balance, preserving any unrelated gains or drains. */
    public static float refund(float balance,float amount,float max){
        if(!Float.isFinite(balance)||!Float.isFinite(amount)||amount<0||!Float.isFinite(max)||max<0)
            throw new IllegalArgumentException("Invalid energy refund");
        return Math.min(max,Math.max(0,balance+amount));
    }
    /** Successful server-side debits count even when another event restores energy in the same tick.
     * The small passive guard drain remains below the original observation threshold. */
    public void paid(float amount){
        if(Float.isFinite(amount)&&amount>.5f){spend=SPEND_TICKS;activity();}
    }
    public float spend(float balance,float amount){
        if(!canPay(balance,amount))throw new IllegalArgumentException("Invalid energy debit");
        paid(amount);
        return balance-amount;
    }
    public void observe(float energy){
        // Compatibility fallback for drains outside the payment paths. Repeated events only refresh timers.
        if(sampled)paid(previous-energy);
        snapshot(energy);
    }
    public void snapshot(float energy){previous=energy;sampled=true;}
    public float multiplier(boolean guard,boolean recovery,boolean burnout){
        if(guard)return 0;
        if(burnout)return .2f;
        if(spend>0||recovery)return .35f;
        return combat>0?.60f:1f;
    }
    public void tick(){if(combat>0)combat--;if(spend>0)spend--;}
    public void reset(float energy){combat=spend=0;snapshot(energy);}
    public static float regenerate(float energy,float max,float rate,float multiplier){
        if(!Float.isFinite(energy))energy=0;
        return Math.max(0,Math.min(max,energy+Math.max(0,rate)*multiplier));
    }
}
