package com.kntrel.mc.underilla.config.dsl;

import com.kntrel.mc.underilla.config.util.TypeToken;
import java.util.Objects;
import java.util.function.Function;

/**
 * Converts an evaluated expression to a type required by its consumer. The compiler uses at
 * most one conversion per expression at a given use site, preferring an exact source and target
 * pair before checking both types by assignability. Equally suitable conversions cannot bind.
 */
public interface ImplicitConversion<S, T> extends Function<S, T> {

    TypeToken<S> sourceType();

    TypeToken<T> targetType();

    static <S, T> ImplicitConversion<S, T> of(
            TypeToken<S> sourceType, TypeToken<T> targetType, Function<S, T> convert) {
        Objects.requireNonNull(sourceType, "sourceType");
        Objects.requireNonNull(targetType, "targetType");
        Objects.requireNonNull(convert, "convert");
        return new ImplicitConversion<>() {
            @Override public TypeToken<S> sourceType() { return sourceType; }
            @Override public TypeToken<T> targetType() { return targetType; }
            @Override public T apply(S value) { return convert.apply(value); }
        };
    }

    static <S, T> ImplicitConversion<S, T> of(
            Class<S> sourceType, Class<T> targetType, Function<S, T> convert) {
        return of(TypeToken.of(sourceType), TypeToken.of(targetType), convert);
    }
}
