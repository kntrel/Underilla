package com.kntrel.mc.underilla.config.dsl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kntrel.mc.underilla.config.util.TypeToken;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;

class OperationTest {

    @Test
    void classFactorySupportsComparisonAndDefaultInfixBinding() {
        Operation lessEqual = Operation.of(
                Integer.class, Integer.class, Boolean.class, Pattern.literal("<="), (a, b) -> a <= b);

        var integer = TypeToken.of(Integer.class);
        var bound = lessEqual.bind("<=", integer, integer);
        assertEquals(integer, bound.aType());
        assertEquals(integer, bound.bType());
        assertEquals(TypeToken.of(Boolean.class), bound.type());
        assertEquals(0, lessEqual.precedence());
        assertEquals(2, lessEqual.pattern().match(Slice.of("<= 64")));
    }

    @Test
    void explicitBindingUsesLeftToRightSourceOrderForMembership() {
        TypeToken<Set<String>> setType = new TypeToken<Set<String>>() {};
        Pattern pattern = Pattern.keyword("in");
        Operation membership = Operation.of(
                TypeToken.of(String.class), setType, TypeToken.of(Boolean.class),
                pattern, 20,
                (value, set) -> set.contains(value));

        var string = TypeToken.of(String.class);
        var bound = membership.bind("in", string, setType);
        assertEquals(string, bound.aType());
        assertSame(setType, bound.bType());
        assertSame(pattern, membership.pattern());
        assertEquals(20, membership.precedence());
    }

    @Test
    void supportsNonBooleanResultsAndExplicitClassBinding() {
        Operation subtraction = Operation.of(
                Integer.class, Integer.class, Integer.class, Pattern.literal("-"),
                30,
                (a, b) -> a - b);

        var integer = TypeToken.of(Integer.class);
        assertEquals(integer, subtraction.bind("-", integer, integer).type());
        assertEquals(30, subtraction.precedence());
    }

    @Test
    void supportsTheTypeTokenFactoryWithDefaultBinding() {
        TypeToken<String> type = TypeToken.of(String.class);
        Operation concatenate = Operation.of(
                type, type, type, Pattern.literal("+"), (a, b) -> a + b);

        var bound = concatenate.bind("+", type, type);
        assertSame(type, bound.aType());
        assertSame(type, bound.bType());
        assertSame(type, bound.type());
    }

    @Test
    void compilingDoesNotComputeAndEvaluationDoesNotRematch() throws Exception {
        AtomicInteger matches = new AtomicInteger();
        AtomicInteger computations = new AtomicInteger();
        Pattern pattern = src -> {
            matches.incrementAndGet();
            return src.charAt(0) == '+' ? 1 : 0;
        };
        Operation addition = Operation.of(
                Integer.class, Integer.class, Integer.class, pattern, (a, b) -> {
                    computations.incrementAndGet();
                    return a + b;
                });

        assertEquals(0, matches.get());
        assertEquals(0, computations.get());
        var grammar = new Grammar<Void>(Grammar.with(Void.class).standard().done().literals(), List.of(addition));
        var compiled = Compiler.of(grammar).compile("2+3", Integer.class);
        assertEquals(1, matches.get());
        assertEquals(0, computations.get());
        assertEquals(5, compiled.apply(null));
        assertEquals(1, matches.get());
        assertEquals(1, computations.get());
    }

    @Test
    void preservesComputationFailuresAndDelegatesOperandValidation() {
        IllegalArgumentException failure = new IllegalArgumentException("invalid operand");
        TypeToken<String> string = TypeToken.of(String.class);
        var bool = TypeToken.of(Boolean.class);
        var failing = new Operation.Bound<>(string, string, bool, (a, b) -> {
            throw failure;
        });
        assertSame(failure, assertThrows(IllegalArgumentException.class, () -> failing.compute().apply("a", "b")));

        var nullable = new Operation.Bound<>(string, string, bool, java.util.Objects::equals);
        assertTrue(nullable.compute().apply(null, null));
        assertFalse(nullable.compute().apply(null, "b"));
    }

    @Test
    void rejectsNullTypesPatternsAndComputations() {
        TypeToken<Integer> type = TypeToken.of(Integer.class);
        Pattern pattern = Pattern.literal("+");
        BiFunction<Integer, Integer, Integer> compute = Integer::sum;

        assertThrows(NullPointerException.class, () -> Operation.of((Class<Integer>) null,
                Integer.class, Integer.class, pattern, compute));
        assertThrows(NullPointerException.class, () -> Operation.of(Integer.class,
                (Class<Integer>) null, Integer.class, pattern, compute));
        assertThrows(NullPointerException.class, () -> Operation.of(Integer.class,
                Integer.class, (Class<Integer>) null, pattern, compute));
        assertThrows(NullPointerException.class, () -> Operation.of((TypeToken<Integer>) null,
                type, type, pattern, compute));
        assertThrows(NullPointerException.class, () -> Operation.of(type,
                (TypeToken<Integer>) null, type, pattern, compute));
        assertThrows(NullPointerException.class, () -> Operation.of(type,
                type, (TypeToken<Integer>) null, pattern, compute));
        assertThrows(NullPointerException.class, () -> Operation.of(type, type, type, null, compute));
        assertThrows(NullPointerException.class, () -> Operation.of(type, type, type, pattern, null));
    }
}
