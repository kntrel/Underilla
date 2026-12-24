package com.kntrel.mc.underilla.config.dsl;

import static com.kntrel.mc.underilla.config.dsl.Transformation.Position.POSTFIX;
import static com.kntrel.mc.underilla.config.dsl.Transformation.Position.PREFIX;
import static org.junit.jupiter.api.Assertions.*;

import com.kntrel.mc.underilla.config.dsl.exception.AmbiguousOperatorException;
import com.kntrel.mc.underilla.config.dsl.exception.AmbiguousTransformationException;
import com.kntrel.mc.underilla.config.dsl.exception.IncompatibleTypesException;
import com.kntrel.mc.underilla.config.dsl.exception.OperandBindingException;
import com.kntrel.mc.underilla.config.util.TypeToken;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class TransformationTest {
    @Test
    void namedFactoriesSetPositionAndRetainGenericTypes() {
        var prefix = Transformation.prefix(String.class, Integer.class, Pattern.literal("#"), String::length);
        assertEquals(PREFIX, prefix.position());
        assertEquals(TypeToken.of(String.class), prefix.inputType());
        assertEquals(TypeToken.of(Integer.class), prefix.bind("#").type());
        assertEquals(3, prefix.bind("#").compute("abc"));

        var strings = new TypeToken<List<String>>() {};
        var postfix = Transformation.postfix(strings, strings, Pattern.literal("!"), List::reversed);
        assertEquals(POSTFIX, postfix.position());
        assertSame(strings, postfix.inputType());
        assertSame(strings, postfix.bind("!").type());
        assertEquals(List.of("b", "a"), postfix.bind("!").compute(List.of("a", "b")));
    }

    @Test
    void onlyTheSelectedOverloadBindsAndItsTextDeterminesTheResultType() throws Exception {
        var bindings = new ArrayList<String>();
        var reads = new AtomicInteger();
        Pattern lookup = Pattern.regex("->\\s*[a-z]+");
        var compiler = Compiler.of(Grammar.with(String.class).standard()
                .runtime(String.class, Pattern.keyword("state"), value -> value)
                .transformation(new Transformation<Object>() {
                    @Override public Position position() { return POSTFIX; }
                    @Override public TypeToken<Object> inputType() { return TypeToken.of(Object.class); }
                    @Override public Pattern pattern() { return lookup; }
                    @Override public Bound<Object, ?> bind(String matched) { return fail("Less specific overload"); }
                })
                .transformation(new Transformation<String>() {
                    @Override public Position position() { return POSTFIX; }
                    @Override public TypeToken<String> inputType() { return TypeToken.of(String.class); }
                    @Override public Pattern pattern() { return lookup; }
                    @Override public Bound<String, ?> bind(String matched) {
                        bindings.add(matched);
                        return switch (matched.substring(2).strip()) {
                            case "axis" -> Bound.of(TypeToken.of(String.class), value -> {
                                reads.incrementAndGet();
                                return value;
                            });
                            case "length" -> Bound.of(TypeToken.of(Integer.class), String::length);
                            case "empty" -> Bound.of(TypeToken.of(Boolean.class), String::isEmpty);
                            default -> throw new IllegalArgumentException(matched);
                        };
                    }
                }).done());

        var axis = compiler.compile("state->axis = 'x'", Boolean.class);
        assertEquals(0, reads.get());
        assertTrue(axis.apply("x"));
        assertFalse(axis.apply("y"));
        assertEquals(2, reads.get());
        assertEquals(4, compiler.compile("state -> length + 1", Integer.class).apply("abc"));
        assertTrue(compiler.compile("not state->empty", Boolean.class).apply("abc"));
        assertEquals(List.of("->axis", "-> length", "->empty"), bindings);
    }

    @Test
    void prefixesBindOnlyTheirOwnTextAndPostfixesRunFirst() throws Exception {
        var compiler = Compiler.of(Grammar.with(Void.class).standard()
                .transformation(new Transformation<Integer>() {
                    @Override public Position position() { return PREFIX; }
                    @Override public TypeToken<Integer> inputType() { return TypeToken.of(Integer.class); }
                    @Override public Pattern pattern() { return Pattern.regex("times[0-9]+"); }
                    @Override public Bound<Integer, ?> bind(String matched) {
                        int factor = Integer.parseInt(matched.substring(5));
                        return Bound.of(TypeToken.of(Integer.class), value -> factor * value);
                    }
                })
                .transformation(Integer.class, Integer.class, POSTFIX, Pattern.literal("!"), value -> value + 1)
                .done());
        assertEquals(13, compiler.compile("times3 2!! + 1", Integer.class).apply(null));
        assertEquals(7, compiler.compile("(times3 2)!", Integer.class).apply(null));
        assertTrue(compiler.compile("2!=3", Boolean.class).apply(null));
    }

    @Test
    void postfixesSupportVectorsDelimitersAndImplicitInputConversions() throws Exception {
        var compiler = Compiler.of(Grammar.with(Void.class).standard()
                .implicitConversion(String.class, Integer.class, Integer::valueOf)
                .transformation(Number.class, Integer.class, POSTFIX, Pattern.literal("!"), n -> n.intValue() + 1)
                .transformation(new TypeToken<List<Integer>>() {}, TypeToken.of(Integer.class), POSTFIX,
                        Pattern.literal(".size"), List::size)
                .done());
        assertEquals(4, compiler.compile("['1'!, (2+3)!, [] .size].size!", Integer.class).apply(null));
        assertEquals(6, compiler.compile("'5'!", Integer.class).apply(null));
    }

    @Test
    void equalLengthMatchesReportAmbiguityBeforeBinding() {
        var postfix = Transformation.postfix(Integer.class, Integer.class, Pattern.literal("+"), n -> n);
        var collision = Compiler.of(Grammar.with(Void.class).standard().transformation(postfix).done());
        var failure = assertThrows(AmbiguousOperatorException.class, () -> collision.compile("1+2", Integer.class));
        assertEquals(1, failure.start());
        assertEquals(2, failure.end());
        assertTrue(failure.candidates().stream().anyMatch(d -> d.kind() == DefinitionSignature.Kind.TRANSFORMATION));
        assertTrue(failure.candidates().stream().anyMatch(d -> d.kind() == DefinitionSignature.Kind.OPERATOR));

        var ambiguous = Compiler.of(Grammar.with(Void.class).literal(Integer.class, Pattern.literal("1"), Integer::valueOf)
                .transformation(postfix).transformation(postfix).done());
        assertThrows(AmbiguousTransformationException.class, () -> ambiguous.compile("1+", Integer.class));
    }

    @Test
    void bindingFailuresHighlightOnlyTheTokenAndResultErrorsSpanTheWholeExpression() {
        var cause = new IllegalArgumentException("bad key");
        var compiler = Compiler.of(Grammar.with(Void.class).standard()
                .transformation(new Transformation<Integer>() {
                    @Override public Position position() { return POSTFIX; }
                    @Override public TypeToken<Integer> inputType() { return TypeToken.of(Integer.class); }
                    @Override public Pattern pattern() { return Pattern.literal("->"); }
                    @Override public Bound<Integer, ?> bind(String matched) { throw cause; }
                })
                .transformation(Integer.class, Boolean.class, POSTFIX, Pattern.literal("?"), x -> x > 0)
                .done());
        var binding = assertThrows(OperandBindingException.class, () -> compiler.compile("(1) ->", Object.class));
        assertSame(cause, binding.getCause());
        assertEquals(DefinitionSignature.Kind.TRANSFORMATION, binding.definition().kind());
        assertEquals(4, binding.start());
        assertEquals(6, binding.end());
        var receiver = assertThrows(IncompatibleTypesException.class, () -> compiler.compile("true->", Object.class));
        assertEquals(4, receiver.start());
        assertEquals(6, receiver.end());
        var result = assertThrows(IncompatibleTypesException.class, () -> compiler.compile(" (1) ? ", Integer.class));
        assertEquals(1, result.start());
        assertEquals(6, result.end());
    }
}
