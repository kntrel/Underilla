package com.kntrel.mc.underilla.config.dsl;

import com.kntrel.mc.underilla.config.dsl.exception.CoercionException;
import com.kntrel.mc.underilla.config.util.TypeToken;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Adapts expressions to the types required by their consumers. */
final class Coercer<C> {
    private static final TypeToken<Object> OBJECT = TypeToken.of(Object.class);

    private final Map<ConversionTypes, List<ImplicitConversion<?, ?>>> conversions = new HashMap<>();

    Coercer(List<ImplicitConversion<?, ?>> conversions) {
        conversions.forEach(this::registerConversion);
    }

    Result<C> coerce(Node<C, ?> node, TypeToken<?> expected) throws CoercionException {
        CoercionException elementFailure = null;
        if (node instanceof Node.Vector<?, ?>) {
            // The Node parameter already establishes the context type.
            @SuppressWarnings("unchecked")
            Node.Vector<C, ?> vector = (Node.Vector<C, ?>) node;
            try {
                return coerceVector(vector, expected);
            } catch (CoercionException exception) {
                elementFailure = exception;
            }
        } else if (expected.isAssignableFrom(node.type())) {
            return new Result<>(node, 0);
        }

        var conversion = findConversion(node.type(), expected);
        if (conversion != null) return new Result<>(convert(node, conversion), 1);
        if (elementFailure != null) throw elementFailure;
        throw new CoercionException(node.type(), expected, node.start(), node.end());
    }

    private Result<C> coerceVector(Node.Vector<C, ?> vector, TypeToken<?> expected) throws CoercionException {
        if (!vector.elements().isEmpty() && expected.isAssignableFrom(vector.type())) {
            return new Result<>(vector, 0);
        }
        return coerceElements(vector, expected, targetElementType(expected));
    }

    private static TypeToken<?> targetElementType(TypeToken<?> expected) {
        var iterable = TypeToken.of(concreteBound(expected.type())).asSupertype(Iterable.class)
                .map(TypeToken::type).orElse(null);
        if (iterable instanceof ParameterizedType parameterized) {
            var element = concreteBound(parameterized.getActualTypeArguments()[0]);
            if (!(element instanceof TypeVariable<?>)) return TypeToken.of(element);
        }
        return OBJECT;
    }

    private static Type concreteBound(Type type) {
        if (type instanceof WildcardType wildcard) {
            var lower = wildcard.getLowerBounds();
            return lower.length > 0 ? lower[0] : wildcard.getUpperBounds()[0];
        }
        return type;
    }

    private <T> Result<C> coerceElements(Node.Vector<C, ?> vector, TypeToken<?> expected, TypeToken<T> elementType) throws CoercionException {
        @SuppressWarnings("unchecked")
        TypeToken<List<T>> listType = (TypeToken<List<T>>) TypeToken.parameterized(List.class, elementType);

        if (!expected.isAssignableFrom(listType)) {
            throw new CoercionException(vector.type(), expected, vector.start(), vector.end());
        }
        if (vector.elements().isEmpty()) {
            return new Result<>(new Node.Vector<>(listType, vector.start(), vector.end(), List.of()), 0);
        }

        // Retyping a nonempty list is more costly than accepting its inferred type.
        int cost = 1;
        List<Node<C, T>> elements = new ArrayList<>(vector.elements().size());
        for (Node<C, ?> element : vector.elements()) {
            Result<C> coerced = this.coerce(element, elementType);
            elements.add(castNode(coerced.node()));
            cost += coerced.cost();
        }
        return new Result<>(new Node.Vector<>(listType, vector.start(), vector.end(), elements), cost);
    }

    private <S, T> Node<C, T> convert(Node<C, ?> node, ImplicitConversion<S, T> conversion) {
        return new Node.Transformation<>(conversion.targetType(), node.start(), node.end(), castNode(node), conversion);
    }

    private <S, T> void registerConversion(ImplicitConversion<S, T> conversion) {
        var registered = ImplicitConversion.of(conversion.sourceType(), conversion.targetType(), conversion);
        var types = new ConversionTypes(registered.sourceType(), registered.targetType());
        conversions.computeIfAbsent(types, key -> new ArrayList<>()).add(registered);
    }

    /** Returns the unique matching conversion, preferring an exact pair of types. */
    private ImplicitConversion<?, ?> findConversion(TypeToken<?> source, TypeToken<?> target) {
        var exact = conversions.get(new ConversionTypes(source, target));
        if (exact != null) return exact.size() == 1 ? exact.getFirst() : null;

        ImplicitConversion<?, ?> match = null;
        for (var entry : conversions.entrySet()) {
            var types = entry.getKey();
            if (!types.source().isAssignableFrom(source) || !target.isAssignableFrom(types.target())) continue;
            var compatible = entry.getValue();
            if (match != null || compatible.size() != 1) return null;
            match = compatible.getFirst();
        }
        return match;
    }

    @SuppressWarnings("unchecked")
    private static <C, T> Node<C, T> castNode(Node<C, ?> node) {
        // The recursive coercion or conversion lookup already checked the required type.
        return (Node<C, T>) node;
    }

    private record ConversionTypes(TypeToken<?> source, TypeToken<?> target) {}

    record Result<C>(Node<C, ?> node, int cost) {}
}
