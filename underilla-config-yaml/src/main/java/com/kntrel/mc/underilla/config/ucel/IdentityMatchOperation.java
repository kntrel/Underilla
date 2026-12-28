package com.kntrel.mc.underilla.config.ucel;

import com.kntrel.mc.underilla.config.dsl.Operation;
import com.kntrel.mc.underilla.config.dsl.Pattern;
import com.kntrel.mc.underilla.config.util.TypeToken;
import com.kntrel.mc.underilla.core.api.ID;

/** Matches an entire ID string against the regular expression on the right. */
final class IdentityMatchOperation implements Operation {
    private static final Pattern PATTERN = Pattern.keyword("match");

    private static final Bound<ID, String, Boolean> BOUND = new Bound<>(
            TypeToken.of(ID.class), TypeToken.of(String.class), TypeToken.of(Boolean.class),
            (lhs, rhs) -> lhs.toString().matches(rhs));

    @Override public Pattern pattern() { return PATTERN; }
    @Override public int precedence() { return 30; }

    @Override
    public Bound<ID, String, Boolean> bind(String matched, TypeToken<?> leftType, TypeToken<?> rightType) {
        return BOUND;
    }
}
