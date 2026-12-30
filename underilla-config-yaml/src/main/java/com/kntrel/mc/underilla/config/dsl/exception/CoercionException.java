package com.kntrel.mc.underilla.config.dsl.exception;

import com.kntrel.mc.underilla.config.util.TypeToken;

/** A compile-time type mismatch at the expression or list element that failed coercion. */
public final class CoercionException extends Exception {
    private static final long serialVersionUID = 1L;

    private final TypeToken<?> actualType;
    private final TypeToken<?> expectedType;
    private final int start;
    private final int end;

    public CoercionException(TypeToken<?> actualType, TypeToken<?> expectedType, int start, int end) {
        // Failure is common when checking overloads. The source span identifies the expression.
        super(null, null, true, false);
        this.actualType = actualType;
        this.expectedType = expectedType;
        this.start = start;
        this.end = end;
    }

    public TypeToken<?> actualType() { return actualType; }
    public TypeToken<?> expectedType() { return expectedType; }
    public int start() { return start; }
    public int end() { return end; }

    @Override
    public String getMessage() {
        return "Cannot coerce " + actualType + " to " + expectedType + " at " + start;
    }
}
