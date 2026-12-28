package com.kntrel.mc.underilla.config.dsl;

import com.kntrel.mc.underilla.config.util.TypeToken;
import java.util.Objects;
import java.util.function.BiFunction;

/**
 * Matches and binds a binary operation in source order {@code {a} {op} {b}}. Operations of equal
 * precedence group from the left: {@code a + b + c} means {@code (a + b) + c}.
 */
public interface Operation {

    /**
     * Creates a left-associative infix operation with precedence zero. Construction does not
     * invoke the pattern or computation.
     */
    static <A, B, R> Operation of(
            TypeToken<A> aType,
            TypeToken<B> bType,
            TypeToken<R> type,
            Pattern pattern,
            BiFunction<A, B, R> compute
    ) {
        return of(aType, bType, type, pattern, 0, compute);
    }

    /** Convenience overload for types that can be represented by classes. */
    static <A, B, R> Operation of(
            Class<A> aType,
            Class<B> bType,
            Class<R> type,
            Pattern pattern,
            BiFunction<A, B, R> compute
    ) {
        return of(TypeToken.of(aType), TypeToken.of(bType), TypeToken.of(type), pattern, compute);
    }

    /** Creates an operation with explicit precedence. */
    static <A, B, R> Operation of(
            TypeToken<A> aType,
            TypeToken<B> bType,
            TypeToken<R> type,
            Pattern pattern,
            int precedence,
            BiFunction<A, B, R> compute) {
        return new OperationImpl(pattern, precedence, new Bound<>(aType, bType, type, compute));
    }

    /** Convenience overload for explicit precedence and types represented by classes. */
    static <A, B, R> Operation of(
            Class<A> aType,
            Class<B> bType,
            Class<R> type,
            Pattern pattern,
            int precedence,
            BiFunction<A, B, R> compute
    ) {
        return of(TypeToken.of(aType), TypeToken.of(bType), TypeToken.of(type),
                pattern, precedence, compute);
    }

    /** Recognizes only the operator text; operand expressions are parsed separately. */
    Pattern pattern();

    /** Higher values bind more tightly; operations of equal precedence group from the left. */
    int precedence();

    /**
     * Binds matched text and the declared, unconverted operand types during compilation.
     * Returns null if this definition does not apply. The compiler asks each matching
     * definition once before using the returned operand types to check conversions and
     * select an overload. Binding receives only type information and runs no evaluator.
     */
    Bound<?, ?, ?> bind(String matched, TypeToken<?> leftType, TypeToken<?> rightType);

    /** The expected operand types, result type, and evaluator for a bound operation. */
    record Bound<A, B, R>(TypeToken<A> aType, TypeToken<B> bType, TypeToken<R> type,
            BiFunction<A, B, R> compute) {
        public Bound {
            Objects.requireNonNull(aType, "aType");
            Objects.requireNonNull(bType, "bType");
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(compute, "compute");
        }
    }
}
