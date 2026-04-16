package gg.mylittleplanet.commons.modifier;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;


public record SimpleModifier<T extends Number>(@Nullable Object source,
                                               @NotNull T amount,
                                               @NotNull ModifierType type) implements Modifier<T> {
}