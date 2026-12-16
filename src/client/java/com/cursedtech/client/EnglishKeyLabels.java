package com.cursedtech.client;

import java.util.Locale;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.text.Text;

/** Keep letter labels tied to the physical key while localizing all other controls. */
public final class EnglishKeyLabels {
    private static final String KEYBOARD = "key.keyboard.";

    private EnglishKeyLabels() {}

    public static Text of(KeyBinding binding) {
        String key = binding.getBoundKeyTranslationKey();
        if (key.startsWith(KEYBOARD) && key.length() == KEYBOARD.length() + 1) {
            char label = key.charAt(KEYBOARD.length());
            if (label >= 'a' && label <= 'z') {
                return Text.literal(Character.toString(label).toUpperCase(Locale.ROOT));
            }
        }
        return binding.getBoundKeyLocalizedText();
    }
}
