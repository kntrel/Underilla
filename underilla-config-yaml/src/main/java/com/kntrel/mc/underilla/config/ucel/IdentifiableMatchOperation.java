package com.kntrel.mc.underilla.config.ucel;

import com.kntrel.mc.underilla.config.dsl.Operation;
import com.kntrel.mc.underilla.config.dsl.Pattern;
import com.kntrel.mc.underilla.config.entity.Identifiable;
import com.kntrel.mc.underilla.config.util.TypeToken;

/** Matches an identifiable value's entire ID string against the regular expression on the right. */
final class IdentifiableMatchOperation implements Operation {
    private static final Pattern PATTERN = Pattern.keyword("match");

    private static final Bound<Identifiable, String, Boolean> BOUND = new Bound<>(
            TypeToken.of(Identifiable.class), TypeToken.of(String.class), TypeToken.of(Boolean.class),
            (lhs, rhs) -> lhs.id().toString().matches(rhs));

    @Override public Pattern pattern() { return PATTERN; }
    @Override public int precedence() { return 30; }

    @Override
    public Bound<Identifiable, String, Boolean> bind(String matched, TypeToken<?> leftType, TypeToken<?> rightType) {
        return BOUND;
    }
}
