package com.kntrel.mc.underilla.config.dsl;

import com.kntrel.mc.underilla.config.util.TypeToken;
import java.util.function.Function;

/** Matches a unary transformation and binds its text after the subject's type is known. */
public interface Transformation<A> {

    /** Postfix transformations bind more tightly than prefixes. Both bind before binary operations. */
    enum Position { PREFIX, POSTFIX }

    /** Creates a prefix transformation with a fixed result type and computation. */
    static <A, R> Transformation<A> prefix(
            TypeToken<A> inputType, TypeToken<R> type, Pattern pattern, Function<A, R> compute) {
        return new TransformationImpl<>(inputType, Position.PREFIX, pattern, Bound.of(type, compute));
    }

    static <A, R> Transformation<A> prefix(
            Class<A> inputType, Class<R> type, Pattern pattern, Function<A, R> compute) {
        return prefix(TypeToken.of(inputType), TypeToken.of(type), pattern, compute);
    }

    /** Creates a postfix transformation with a fixed result type and computation. */
    static <A, R> Transformation<A> postfix(
            TypeToken<A> inputType, TypeToken<R> type, Pattern pattern, Function<A, R> compute) {
        return new TransformationImpl<>(inputType, Position.POSTFIX, pattern, Bound.of(type, compute));
    }

    static <A, R> Transformation<A> postfix(
            Class<A> inputType, Class<R> type, Pattern pattern, Function<A, R> compute) {
        return postfix(TypeToken.of(inputType), TypeToken.of(type), pattern, compute);
    }

    TypeToken<A> inputType();

    Position position();

    /** Matches the transformation text only. The parser reads the subject separately. */
    Pattern pattern();

    /** Resolves the result type and computation once per selected occurrence during compilation. */
    Bound<A, ?> bind(String matched);

    /** Computes a result from the evaluated subject. */
    interface Bound<A, R> {
        static <A, R> Bound<A, R> of(TypeToken<R> type, Function<A, R> evaluator) {
            return new TransformationImpl.Bound<>(type, evaluator);
        }

        TypeToken<R> type();

        R compute(A subject);
    }
}
