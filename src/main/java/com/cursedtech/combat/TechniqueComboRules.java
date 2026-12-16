package com.cursedtech.combat;

import java.util.UUID;

/** A confirmed, target-bound technique chain. One follow-up consumes the window. */
public final class TechniqueComboRules {
    private TechniqueComboRules(){}
    public record Bonus(String id,int energy){}
    public record Window(String ability,UUID target,long start,long expires,long epoch){
        public boolean valid(long now,long currentEpoch){return epoch==currentEpoch&&now>=start&&now<expires;}
    }
    public record Step(Window next,Bonus bonus){}
    public static Bonus pair(String first,String second){
        return switch(first+":"+second){
            case "dismantle:cleave" -> new Bonus("sukuna",5);
            case "divergent_fist:black_flash" -> new Bonus("yuji",4);
            case "black_flash:combo" -> new Bonus("yuji",5);
            case "yuta_slash:rika_beam" -> new Bonus("yuta",6);
            case "blue:red","red:blue" -> new Bonus("gojo",5);
            case "blue:purple","red:purple" -> new Bonus("gojo",8);
            case "divine_dogs:nue","nue:divine_dogs" -> new Bonus("megumi",6);
            default -> null;
        };
    }
    public static Step hit(Window previous,String ability,UUID target,long now,long epoch){
        if(previous!=null&&previous.valid(now,epoch)&&previous.target.equals(target)){
            Bonus bonus=pair(previous.ability,ability);
            if(bonus!=null)return new Step(null,bonus);
        }
        // Only designated openers create a window, and only the first hit of each cast is submitted.
        int duration=switch(ability){case "dismantle","divergent_fist","black_flash" -> 48;case "yuta_slash" -> 65;case "blue","red" -> 100;case "divine_dogs","nue" -> 120;default -> 0;};
        return new Step(duration==0?null:new Window(ability,target,now,now+duration,epoch),null);
    }
}
