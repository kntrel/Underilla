package com.kntrel.mc.underilla.config.dsl;

import com.kntrel.mc.underilla.config.util.TypeToken;
import java.util.Objects;
import java.util.function.Function;

record TransformationImpl<A, R>(
        TypeToken<A> inputType,
        Position position,
        Pattern pattern,
        Transformation.Bound<A, R> bound
) implements Transformation<A> {

    TransformationImpl {
        Objects.requireNonNull(inputType, "inputType");
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(pattern, "pattern");
        Objects.requireNonNull(bound, "bound");
    }

    @Override
    public Transformation.Bound<A, R> bind(String matched) {
        Objects.requireNonNull(matched, "matched");
        return bound;
    }

    record Bound<A, R>(TypeToken<R> type, Function<A, R> evaluator) implements Transformation.Bound<A, R> {
        Bound {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(evaluator, "evaluator");
        }

        @Override
        public R compute(A subject) { return evaluator.apply(subject); }
    }
}
