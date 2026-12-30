package com.kntrel.mc.underilla.config.dsl;

import com.kntrel.mc.underilla.config.util.TypeToken;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/** Tests membership in an iterable whose elements are typed by the left operand. */
final class InOperation implements Operation {
    private static final Pattern PATTERN = Pattern.keyword("in");
    private static final TypeToken<Boolean> BOOLEAN = TypeToken.of(Boolean.class);

    @Override public Pattern pattern() { return PATTERN; }
    @Override public int precedence() { return 40; }

    @Override
    public Bound<?, ?, Boolean> bind(String matched, TypeToken<?> leftType, TypeToken<?> rightType) {
        // Generic arguments use the boxed form of a primitive operand.
        var elementType = leftType.type() instanceof Class<?> raw && raw.isPrimitive()
                ? TypeToken.commonParent(List.of(leftType)) : leftType;
        @SuppressWarnings("unchecked")
        var iterableType = (TypeToken<Iterable<?>>) TypeToken.parameterized(Iterable.class, elementType);
        return new Bound<>(leftType, iterableType, BOOLEAN, InOperation::contains);
    }

    private static boolean contains(Object value, Iterable<?> items) {
        if (items instanceof Collection<?> collection) {
            return collection.contains(value);
        }
        for (Object item : items) {
            if (Objects.equals(value, item)) return true;
        }
        return false;
    }
}
