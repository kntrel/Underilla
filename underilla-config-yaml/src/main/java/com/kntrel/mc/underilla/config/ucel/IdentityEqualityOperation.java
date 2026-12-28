package com.kntrel.mc.underilla.config.ucel;

import com.kntrel.mc.underilla.config.dsl.Operation;
import com.kntrel.mc.underilla.config.dsl.Pattern;
import com.kntrel.mc.underilla.config.entity.Identifiable;
import com.kntrel.mc.underilla.config.util.TypeToken;
import com.kntrel.mc.underilla.core.api.ID;

/** Compares an identifiable value's ID with another ID. */
final class IdentityEqualityOperation implements Operation {
    private final Pattern pattern;
    private final Bound<Identifiable, ID, Boolean> bound;

    /** Creates the {@code =} operation. */
    IdentityEqualityOperation() {
        this(false);
    }

    /** Creates {@code !=} when negated, or {@code =} otherwise. */
    IdentityEqualityOperation(boolean negated) {
        this.pattern = Pattern.literal(negated ? "!=" : "=");
        this.bound = new Bound<>(TypeToken.of(Identifiable.class), TypeToken.of(ID.class),
                TypeToken.of(Boolean.class), (lhs, rhs) -> lhs.id().equals(rhs) != negated);
    }

    @Override public Pattern pattern() { return pattern; }
    @Override public int precedence() { return 30; }

    @Override
    public Bound<Identifiable, ID, Boolean> bind(String matched, TypeToken<?> leftType, TypeToken<?> rightType) {
        return bound;
    }
}
