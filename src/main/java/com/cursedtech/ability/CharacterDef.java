package com.cursedtech.ability;

import java.util.List;

public record CharacterDef(String id, int color, int maxEnergy, float regen, List<Ability> abilities, Passive passive) {
}
