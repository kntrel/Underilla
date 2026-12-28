package com.kntrel.mc.underilla.config.dsl;

import com.kntrel.mc.underilla.config.util.TypeToken;
import java.util.Objects;

record OperationImpl(
        Pattern pattern,
        int precedence,
        Bound<?, ?, ?> bound
) implements Operation {

    OperationImpl {
        Objects.requireNonNull(pattern, "pattern");
        Objects.requireNonNull(bound, "bound");
    }

    @Override
    public Bound<?, ?, ?> bind(String matched, TypeToken<?> leftType, TypeToken<?> rightType) {
        return bound;
    }
}
