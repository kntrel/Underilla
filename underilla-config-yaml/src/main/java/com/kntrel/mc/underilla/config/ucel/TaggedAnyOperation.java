package com.kntrel.mc.underilla.config.ucel;

import com.kntrel.mc.underilla.config.dsl.Operation;
import com.kntrel.mc.underilla.config.dsl.Pattern;
import com.kntrel.mc.underilla.config.entity.Taggable;
import com.kntrel.mc.underilla.config.util.TypeToken;
import com.kntrel.mc.underilla.core.api.ID;
import java.util.Collection;

/** Tests whether at least one requested tag belongs to the taggable value. */
final class TaggedAnyOperation implements Operation {
    private static final TypeToken<Collection<ID>> TAGS = new TypeToken<>() {};
    private static final Pattern PATTERN = TaggedOperation.qualifiedPattern("any");

    private static final Bound<Taggable, Collection<ID>, Boolean> BOUND = new Bound<>(
            TypeToken.of(Taggable.class), TAGS, TypeToken.of(Boolean.class),
            TaggedAnyOperation::containsAny);

    @Override public Pattern pattern() { return PATTERN; }
    @Override public int precedence() { return 40; }

    @Override
    public Bound<Taggable, Collection<ID>, Boolean> bind(String matched, TypeToken<?> leftType, TypeToken<?> rightType) {
        return BOUND;
    }

    private static boolean containsAny(Taggable lhs, Collection<ID> rhs) {
        var tags = lhs.tags();
        for (ID requested : rhs) {
            if (tags.contains(requested)) return true;
        }
        return false;
    }
}
