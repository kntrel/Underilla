package com.kntrel.mc.underilla.config.dsl;

import com.kntrel.mc.underilla.config.util.TypeToken;
import java.util.List;
import java.util.Objects;

/** Captured metadata. Operand types may be empty and the result type null before binding. */
public record DefinitionSignature(Kind kind, Pattern pattern, List<TypeToken<?>> operandTypes, TypeToken<?> resultType) {
    public enum Kind { LITERAL, RUNTIME_VALUE, OPERATOR, TRANSFORMATION }
    public DefinitionSignature {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(pattern, "pattern");
        operandTypes = List.copyOf(operandTypes);
    }
}
