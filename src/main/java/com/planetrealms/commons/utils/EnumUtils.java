package com.planetrealms.commons.utils;

import lombok.experimental.UtilityClass;
import org.jetbrains.annotations.NotNull;

@UtilityClass
public class EnumUtils {

    public static @NotNull String getFancyName(@NotNull Enum<?> enumName) {
        final String[] words = enumName.name()
                .toLowerCase()
                .replace("_", " ")
                .split(" ");
        final StringBuilder sb = new StringBuilder();
        for (String word : words) {
            if (!word.isEmpty()) {
                sb.append(Character.toUpperCase(word.charAt(0)));
                if (word.length() > 1)
                    sb.append(word.substring(1));

                sb.append(' ');
            }
        }
        return sb.toString()
                .trim();
    }
}
