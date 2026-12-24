package com.kntrel.mc.underilla.config.dsl.exception;

import com.kntrel.mc.underilla.config.dsl.DefinitionSignature;

import java.util.Objects;

/** Failed to bind an operand or transformation. The original callback failure is retained as the cause. */
public final class OperandBindingException extends DslCompilationException {
    private static final long serialVersionUID = 1L;
    private final DefinitionSignature definition;
    public OperandBindingException(String expression, int cursor, int end, DefinitionSignature definition, Throwable cause) {
        super(expression, cursor, end, Objects.requireNonNull(cause, "cause"));
        this.definition = Objects.requireNonNull(definition, "definition");
    }
    public DefinitionSignature definition() { return definition; }
    @Override
    public String getMessage() {
        String kind = definition.kind() == DefinitionSignature.Kind.TRANSFORMATION ? "transformation" : "operand";
        return diagnostic("Failed to bind " + kind + " '" + offendingText() + "' at " + cursor()
                + " as " + Diagnostics.signature(definition) + ": " + Diagnostics.cause(getCause()));
    }
}
