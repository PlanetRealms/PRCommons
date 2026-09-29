package com.planetrealms.commons.modifier;

import com.planetrealms.commons.utils.NumberUtils;
import lombok.Getter;
import lombok.ToString;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Getter
@ToString
public class ModifiableAmount<T extends Number> {
    private final @NotNull Class<T> clazz;
    private final @NotNull T baseAmount;
    private final @NotNull List<Modifier<Double>> modifiers;

    // Caches for performance (optional)
    private transient T cachedFinalAmount;
    private transient boolean cacheValid = false;

    public ModifiableAmount(final @NotNull T baseAmount) {
        this.clazz = (Class<T>) baseAmount.getClass();
        this.baseAmount = baseAmount;
        this.modifiers = new ArrayList<>();
    }

    public ModifiableAmount(final @NotNull Class<T> clazz, final @NotNull T baseAmount) {
        this.clazz = clazz;
        this.baseAmount = baseAmount;
        this.modifiers = new ArrayList<>();
    }

    /**
     * Adds a modifier to this amount
     */
    public void addModifier(final @NotNull Modifier<Double> modifier) {
        this.modifiers.add(modifier);
        this.invalidateCache();
    }

    /**
     * Removes a specific modifier instance
     */
    public boolean removeModifier(final @NotNull Modifier<Double> modifier) {
        boolean removed = this.modifiers.remove(modifier);
        if (removed)
            this.invalidateCache();
        return removed;
    }

    /**
     * Removes all modifiers from a specific source
     */
    public int removeModifiersFromSource(final @Nullable Object source) {
        int removed = 0;
        final Iterator<Modifier<Double>> iterator = modifiers.iterator();
        while (iterator.hasNext()) {
            final Modifier<Double> modifier = iterator.next();
            if (Objects.equals(modifier.source(), source)) {
                iterator.remove();
                removed++;
            }
        }
        if (removed > 0)
            this.invalidateCache();
        return removed;
    }

    /**
     * Removes all modifiers of a specific type
     */
    public int removeModifiersOfType(final @NotNull ModifierType type) {
        int removed = modifiers.removeIf(modifier -> modifier.type() == type) ? 1 : 0;
        if (removed > 0)
            this.invalidateCache();
        return removed;
    }

    /**
     * Clears all modifiers
     */
    public void clearModifiers() {
        modifiers.clear();
        this.invalidateCache();
    }

    /**
     * Gets all modifiers from a specific source
     */
    public @NotNull List<@NotNull Modifier<Double>> getModifiersFromSource(final @Nullable Object source) {
        return modifiers.stream()
                .filter(modifier -> Objects.equals(modifier.source(), source))
                .toList();
    }

    /**
     * Gets all modifiers from sources matching a predicate
     */
    public @NotNull List<@NotNull Modifier<Double>> getModifiersFromSource(
            final @NotNull Predicate<@NotNull Object> sourcePredicate) {
        return modifiers.stream()
                .filter(modifier -> sourcePredicate.test(modifier.source()))
                .toList();
    }

    /**
     * Gets all modifiers of a specific type
     */
    public @NotNull List<@NotNull Modifier<Double>> getModifiersOfType(final @NotNull ModifierType type) {
        return modifiers.stream()
                .filter(modifier -> modifier.type() == type)
                .toList();
    }

    /**
     * Gets the total amount added from a specific source (both flat and
     * multiplicative)
     */
    public @NotNull T getTotalFromSource(final @Nullable Object source) {
        double flatTotal = 0;
        double multiplicativeTotal = 1;

        for (Modifier<Double> modifier : modifiers) {
            if (!Objects.equals(modifier.source(), source))
                continue;

            if (modifier.type() == ModifierType.FLAT) {
                flatTotal += modifier.amount();
            } else if (modifier.type() == ModifierType.MULTIPLICATIVE) {
                multiplicativeTotal *= (1 + modifier.amount());
            }
        }

        // Calculate the contribution from this source
        final double contribution = (baseAmount.doubleValue() * multiplicativeTotal) + flatTotal
                - baseAmount.doubleValue();
        return NumberUtils.getGeneric(contribution, clazz);
    }

    public @NotNull T getTotalFromSource(final @NotNull Predicate<@NotNull Object> sourcePredicate) {
        double flatTotal = 0;
        double multiplicativeTotal = 1;

        for (Modifier<Double> modifier : modifiers) {
            if (!sourcePredicate.test(modifier.source()))
                continue;

            if (modifier.type() == ModifierType.FLAT) {
                flatTotal += modifier.amount();
            } else if (modifier.type() == ModifierType.MULTIPLICATIVE) {
                multiplicativeTotal *= (1 + modifier.amount());
            }
        }

        // Calculate the contribution from this source
        final double contribution = (baseAmount.doubleValue() * multiplicativeTotal) + flatTotal
                - baseAmount.doubleValue();
        return NumberUtils.getGeneric(contribution, clazz);
    }

    /**
     * Gets only the flat amount added from a specific source
     */
    public @NotNull T getFlatAmountFromSource(final @Nullable Object source) {
        final double total = modifiers.stream()
                .filter(modifier -> Objects.equals(modifier.source(), source))
                .filter(modifier -> modifier.type() == ModifierType.FLAT)
                .mapToDouble(Modifier::amount)
                .sum();
        return NumberUtils.getGeneric(total, clazz);
    }

    /**
     * Gets the combined multiplier from a specific source (as a percentage, e.g.,
     * 0.2 for +20%)
     */
    public double getMultiplierFromSource(final @Nullable Object source) {
        double multiplier = 1;
        for (Modifier<Double> modifier : modifiers)
            if (Objects.equals(modifier.source(), source) && modifier.type() == ModifierType.MULTIPLICATIVE)
                multiplier *= (1 + modifier.amount());
        return multiplier - 1; // Return as percentage increase
    }

    /**
     * Gets the total flat amount from all sources
     */
    public @NotNull T getTotalFlatAmount() {
        final double total = modifiers.stream()
                .filter(modifier -> modifier.type() == ModifierType.FLAT)
                .mapToDouble(Modifier::amount)
                .sum();
        return NumberUtils.getGeneric(total, clazz);
    }

    /**
     * Gets the total multiplier from all sources
     */
    public double getTotalMultiplier() {
        double multiplier = 1;
        for (Modifier<Double> modifier : modifiers)
            if (modifier.type() == ModifierType.MULTIPLICATIVE)
                multiplier *= (1 + modifier.amount());
        return multiplier;
    }

    /**
     * Calculates the final amount after all modifiers Order of operations: (base +
     * flat modifiers) * multiplicative modifiers
     */
    public @NotNull T getFinalAmount() {
        if (cacheValid && cachedFinalAmount != null)
            return cachedFinalAmount;

        final double result = this.calculateFinalAmount(this.baseAmount);
        this.cachedFinalAmount = NumberUtils.getGeneric(result, clazz);
        this.cacheValid = true;
        return cachedFinalAmount;
    }

    /**
     * Calculates the final amount with a custom base amount
     */
    public @NotNull T getFinalAmount(final @NotNull T customBaseAmount) {
        final double result = this.calculateFinalAmount(customBaseAmount);
        return NumberUtils.getGeneric(result, clazz);
    }

    private double calculateFinalAmount(final @NotNull T base) {
        double flatTotal = base.doubleValue();
        double multiplierTotal = 1;

        for (Modifier<Double> modifier : modifiers) {
            if (modifier.type() == ModifierType.FLAT) {
                flatTotal += modifier.amount();
            } else if (modifier.type() == ModifierType.MULTIPLICATIVE) {
                // Each multiplicative modifier is treated as (1 + amount)
                // e.g., 0.2 means +20%, so multiply by 1.2
                multiplierTotal *= (1 + modifier.amount());
            }
        }

        return flatTotal * multiplierTotal;
    }

    /**
     * Gets a breakdown of all modifiers by source
     */
    public @NotNull Map<@NotNull Object, @NotNull List<@NotNull Modifier<Double>>> getModifiersBySource() {
        return modifiers.stream()
                .filter(modifier -> modifier.source() != null)
                .collect(Collectors.groupingBy(
                        Modifier::source,
                        LinkedHashMap::new,
                        Collectors.toList()));
    }

    /**
     * Checks if there are any modifiers from a specific source
     */
    public boolean hasModifiersFromSource(final @Nullable Object source) {
        return modifiers.stream()
                .anyMatch(modifier -> Objects.equals(modifier.source(), source));
    }

    /**
     * Gets the number of modifiers
     */
    public int getModifierCount() {
        return modifiers.size();
    }

    /**
     * Gets an unmodifiable view of all modifiers
     */
    @Unmodifiable
    public @NotNull List<@NotNull Modifier<Double>> getModifiers() {
        return Collections.unmodifiableList(modifiers);
    }

    private void invalidateCache() {
        this.cacheValid = false;
        this.cachedFinalAmount = null;
    }

    /**
     * Adds a flat modifier from a specific source
     */
    public @NotNull Modifier<Double> addFlatAmount(final @Nullable Object source, final @NotNull Number amount) {
        final var modifier = new SimpleModifier<>(
                source,
                amount.doubleValue(),
                ModifierType.FLAT);
        this.addModifier(modifier);
        return modifier;
    }

    /**
     * Adds a multiplicative modifier from a specific source
     */
    public @NotNull Modifier<Double> addMultiplier(final @Nullable Object source, final @NotNull Number multiplier) {
        final var modifier = new SimpleModifier<>(
                source,
                multiplier.doubleValue(),
                ModifierType.MULTIPLICATIVE);
        this.addModifier(modifier);
        return modifier;
    }
}
