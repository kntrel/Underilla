package com.kntrel.mc.underilla.config.dsl;

import com.kntrel.mc.underilla.config.util.TypeToken;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Indexes registered conversions by their source and target types. */
final class ConversionResolver {
    private final Map<Types, List<ImplicitConversion<?, ?>>> registrations = new HashMap<>();

    <S, T> void register(ImplicitConversion<S, T> conversion) {
        var registered = ImplicitConversion.of(conversion.sourceType(), conversion.targetType(), conversion);
        var types = new Types(registered.sourceType(), registered.targetType());
        registrations.computeIfAbsent(types, key -> new ArrayList<>()).add(registered);
    }

    /** Returns the unique match, or null if the applicable conversions are absent or ambiguous. */
    ImplicitConversion<?, ?> resolve(TypeToken<?> source, TypeToken<?> target) {
        var exact = registrations.get(new Types(source, target));
        if (exact != null) return exact.size() == 1 ? exact.getFirst() : null;

        ImplicitConversion<?, ?> match = null;
        for (var entry : registrations.entrySet()) {
            var types = entry.getKey();
            if (!types.source().isAssignableFrom(source) || !target.isAssignableFrom(types.target())) continue;
            var compatible = entry.getValue();
            if (match != null || compatible.size() != 1) return null;
            match = compatible.getFirst();
        }
        return match;
    }

    private record Types(TypeToken<?> source, TypeToken<?> target) {}
}
