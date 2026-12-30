package com.kntrel.mc.underilla.config.dsl;

import com.kntrel.mc.underilla.config.dsl.exception.CoercionException;
import com.kntrel.mc.underilla.config.util.TypeToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class CoercerTest {

    private Coercer<Object> coercer;

    @BeforeEach
    public void setup() {
        List<ImplicitConversion<?, ?>> conversions = List.of(
                ImplicitConversion.of(String.class, Integer.class, Integer::valueOf)
        );

        this.coercer = new Coercer<>(conversions);
    }


    @Test void assignableTypeCoercion() {

        Node<Object, Integer> source = new Node.Literal<>(TypeToken.of(Integer.class), 0, 1, 5);
        TypeToken<Number> expected = TypeToken.of(Number.class);

        Node<Object, ?> coerced = assertDoesNotThrow(() -> this.coercer.coerce(source, expected).node());
        assertTrue(expected.isAssignableFrom(coerced.type()));

    }

    @Test void implicitConversion() {
        Node<Object, String> sourceA = new Node.Literal<>(TypeToken.of(String.class), 0, 1, "6");
        TypeToken<Number> expectedA = TypeToken.of(Number.class);

        Node<Object, ?> coerced = assertDoesNotThrow(() -> this.coercer.coerce(sourceA, expectedA).node());
        assertTrue(expectedA.isAssignableFrom(coerced.type()));
        assertEquals(6, coerced.evaluate(new Object()));

        Node<Object, List<String>> sourceB = new Node.Vector<Object, String>(new TypeToken<List<String>>() {}, 0, 1, List.of(
                new Node.Literal<>(TypeToken.of(String.class), 0, 1, "1"),
                new Node.Literal<>(TypeToken.of(String.class), 0, 1, "2"),
                new Node.Literal<>(TypeToken.of(String.class), 0, 1, "3")
        ));
        TypeToken<Collection<Integer>> expectedB = new TypeToken<>() {};

        coerced = assertDoesNotThrow(() -> this.coercer.coerce(sourceB, expectedB).node());
        assertTrue(expectedB.isAssignableFrom(coerced.type()));

        @SuppressWarnings("unchecked")
        Node.Vector<Object, ?> vector = assertInstanceOf(Node.Vector.class, coerced);
        assertEquals(new TypeToken<List<Integer>>() {}, vector.type());

        assertEquals(List.of(1, 2, 3), vector.evaluate(new Object()));
    }

    @Test void emptyVectorCoercion() {
        Node<Object, List<CoercerTest>> source = new Node.Vector<>(new TypeToken<>() {}, 0, 1, List.of());
        TypeToken<List<Boolean>> expected = new TypeToken<>() {};

        Node<Object, ?> coerced = assertDoesNotThrow(() -> this.coercer.coerce(source, expected).node());

        assertEquals(expected, coerced.type());
    }

    @Test void empty2DVectorCoercion() {
        Node<Object, List<List<?>>> source = new Node.Vector<>(new TypeToken<>() {}, 0, 1, List.of(
                new Node.Vector<Object, CoercerTest>(new TypeToken<>() {}, 0, 1, List.of()),
                new Node.Vector<>(new TypeToken<>() {}, 0, 1, List.of(
                        new Node.Literal<>(TypeToken.of(String.class), 0, 1, "1"),
                        new Node.Literal<>(TypeToken.of(String.class), 0, 1, "2"),
                        new Node.Literal<>(TypeToken.of(String.class), 0, 1, "3")
                )),
                new Node.Vector<>(new TypeToken<>() {}, 0, 1, List.of(
                        new Node.Literal<>(TypeToken.of(Integer.class), 0, 1, 4),
                        new Node.Literal<>(TypeToken.of(Integer.class), 0, 1, 5),
                        new Node.Literal<>(TypeToken.of(Integer.class), 0, 1, 6)
                ))
        ));
        TypeToken<Iterable<Collection<Number>>> expected = new TypeToken<>() {};

        Node<Object, ?> coerced = assertDoesNotThrow(() -> this.coercer.coerce(source, expected).node());

        assertTrue(expected.isAssignableFrom(coerced.type()));

        List<List<Number>> required = List.of(
                List.of(),
                List.of(1, 2, 3),
                List.of(4, 5, 6)
        );

        assertEquals(required, coerced.evaluate(new Object()));
    }
}
