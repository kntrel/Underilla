package com.kntrel.mc.underilla.config.ucel;

import com.kntrel.mc.underilla.config.dsl.Operation;
import com.kntrel.mc.underilla.config.dsl.Pattern;
import com.kntrel.mc.underilla.config.entity.Taggable;
import com.kntrel.mc.underilla.config.util.TypeToken;
import com.kntrel.mc.underilla.core.api.ID;
import java.util.Collection;

/** Tests whether every requested tag belongs to the taggable value. */
final class TaggedAllOperation implements Operation {
    private static final TypeToken<Collection<ID>> TAGS = new TypeToken<>() {};
    private static final Pattern ALL = TaggedOperation.qualifiedPattern("all");
    private static final Pattern TAGGED = Pattern.keyword("tagged");
    private static final Pattern PATTERN = source -> {
        int qualified = ALL.match(source);
        return qualified > 0 ? qualified : TAGGED.match(source);
    };

    private static final Bound<Taggable, Collection<ID>, Boolean> BOUND = new Bound<>(
            TypeToken.of(Taggable.class), TAGS, TypeToken.of(Boolean.class),
            (lhs, rhs) -> lhs.tags().containsAll(rhs));

    @Override public Pattern pattern() { return PATTERN; }
    @Override public int precedence() { return 40; }

    @Override
    public Bound<Taggable, Collection<ID>, Boolean> bind(String matched, TypeToken<?> leftType, TypeToken<?> rightType) {
        return BOUND;
    }
}
