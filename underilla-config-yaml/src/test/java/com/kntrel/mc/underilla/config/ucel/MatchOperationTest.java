package com.kntrel.mc.underilla.config.ucel;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kntrel.mc.underilla.config.dsl.Compiler;
import com.kntrel.mc.underilla.config.dsl.Grammar;
import com.kntrel.mc.underilla.config.dsl.Pattern;
import com.kntrel.mc.underilla.config.dsl.exception.DslCompilationException;
import com.kntrel.mc.underilla.config.entity.Identifiable;
import com.kntrel.mc.underilla.config.util.TypeToken;
import com.kntrel.mc.underilla.core.api.ID;
import java.util.regex.PatternSyntaxException;
import org.junit.jupiter.api.Test;

class MatchOperationTest {
    private static final ID STONE = ID.of("minecraft:stone");

    @Test
    void matchesEntireStringsWithTheRegexOnTheRight() {
        var operation = new MatchOperation().bind("match", TypeToken.of(String.class), TypeToken.of(String.class));
        assertTrue(operation.compute().apply("minecraft:stone", "minecraft:.*"));
        assertFalse(operation.compute().apply("minecraft:stone", "stone"));
        assertFalse(operation.compute().apply("minecraft:stone", "minecraft:dirt"));
        assertTrue(operation.compute().apply("", ".*"));
    }

    @Test
    void matchesIdsIncludingTheirNamespace() {
        var operation = new IdentityMatchOperation().bind("match", TypeToken.of(ID.class), TypeToken.of(String.class));
        assertTrue(operation.compute().apply(STONE, "minecraft:st.*"));
        assertFalse(operation.compute().apply(STONE, "stone"));
        assertFalse(operation.compute().apply(STONE, "other:.*"));
    }

    @Test
    void matchesIdentifiableIds() {
        var operation = new IdentifiableMatchOperation().bind(
                "match", TypeToken.of(Identifiable.class), TypeToken.of(String.class));
        Identifiable candidate = () -> STONE;
        assertTrue(operation.compute().apply(candidate, "minecraft:st.*"));
        assertFalse(operation.compute().apply(candidate, "stone"));
        assertFalse(operation.compute().apply(candidate, "minecraft:dirt"));
    }

    @Test
    void rejectsInvalidRegexes() {
        var string = TypeToken.of(String.class);
        var match = new MatchOperation().bind("match", string, string);
        var matchId = new IdentityMatchOperation().bind("match", TypeToken.of(ID.class), string);
        var matchIdentifiable = new IdentifiableMatchOperation().bind("match", TypeToken.of(Identifiable.class), string);
        assertThrows(PatternSyntaxException.class, () -> match.compute().apply("stone", "["));
        assertThrows(PatternSyntaxException.class, () -> matchId.compute().apply(STONE, "["));
        assertThrows(PatternSyntaxException.class, () -> matchIdentifiable.compute().apply(() -> STONE, "["));
    }

    @Test
    void compilerResolvesOverloadsAndBooleanPrecedence() throws Exception {
        var compiler = Compiler.of(Grammar.with(Identifiable.class).standard()
                .operation(new MatchOperation())
                .operation(new IdentityMatchOperation())
                .operation(new IdentifiableMatchOperation())
                .literal(new IdLiteral())
                .runtime(Identifiable.class, Pattern.keyword("candidate"), context -> context)
                .done());
        Identifiable candidate = () -> STONE;
        assertTrue(compiler.compile("'minecraft:stone' match 'minecraft:.*'", Boolean.class).apply(candidate));
        assertTrue(compiler.compile("@minecraft:stone match 'minecraft:.*'", Boolean.class).apply(candidate));
        assertTrue(compiler.compile("candidate match 'minecraft:.*'", Boolean.class).apply(candidate));
        assertFalse(compiler.compile("candidate match 'minecraft:dirt'", Boolean.class).apply(candidate));
        assertFalse(compiler.compile("candidate match 'minecraft:.*' and false", Boolean.class).apply(candidate));
        assertTrue(compiler.compile("false or candidate match 'minecraft:.*'", Boolean.class).apply(candidate));
        assertThrows(DslCompilationException.class, () -> compiler.compile("candidate match @minecraft:stone", Boolean.class));
        assertThrows(DslCompilationException.class, () -> compiler.compile("1 match '.*'", Boolean.class));
        assertThrows(DslCompilationException.class, () -> compiler.compile("candidate matcher '.*'", Boolean.class));
    }
}
