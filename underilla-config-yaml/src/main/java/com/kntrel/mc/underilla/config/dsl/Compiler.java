package com.kntrel.mc.underilla.config.dsl;

import com.kntrel.mc.underilla.config.dsl.exception.AmbiguousOperandException;
import com.kntrel.mc.underilla.config.dsl.exception.AmbiguousOperatorException;
import com.kntrel.mc.underilla.config.dsl.exception.AmbiguousTransformationException;
import com.kntrel.mc.underilla.config.dsl.exception.DslCompilationException;
import com.kntrel.mc.underilla.config.dsl.exception.IncompatibleTypesException;
import com.kntrel.mc.underilla.config.dsl.exception.InvalidGrammarException;
import com.kntrel.mc.underilla.config.dsl.exception.OperandBindingException;
import com.kntrel.mc.underilla.config.dsl.exception.PatternEvaluationException;
import com.kntrel.mc.underilla.config.dsl.exception.UnexpectedTokenException;
import com.kntrel.mc.underilla.config.dsl.exception.UnresolvedOperandException;

import com.kntrel.mc.underilla.config.util.TypeToken;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Compiles expressions to context-to-result functions. Parentheses provide grouping;
 * postfix transformations bind before prefixes, and both bind before binary operations.
 * Equal-length matches between postfix and binary syntax are ambiguous. Higher precedence binds more tightly
 * and equal precedence groups from the left. Patterns
 * match at the current cursor, with longest matches winning. Equal-length operand matches
 * are ambiguous; operator overloads are selected by their declared operand types and must
 * agree on precedence for the matched text. Overloads requiring fewer implicit conversions
 * take precedence, then the most specific compatible overload wins. Equally specific or
 * incomparable overloads are ambiguous.
 *
 * <p>Operands and results support declared-type assignability, including generic supertypes
 * and wildcard bounds. Primitive and boxed types are equivalent. No numeric promotion or
 * inference of unresolved type variables is performed. Registered implicit conversions can
 * adapt an operand or result when direct assignment fails. Literals
 * are parsed once during compilation; runtime values and operations run during evaluation.
 *
 * <p>Each compilation has independent parser state. Definition metadata is captured at
 * construction; supplied patterns, parsers, and computations retain their own thread-safety
 * semantics. Parentheses at token boundaries are reserved for grouping; square brackets
 * and commas delimit list expressions. Nonempty lists infer their element type from the
 * nearest common superclass of their declared element types, boxing primitives first.
 * Empty list element types are inferred from siblings or the selected consumer, defaulting
 * to Object when the consumer provides no element type. Generic assignability stays invariant.
 */
public final class Compiler<C> {

    private final List<OperandDefinition<C>> operands;
    private final List<OperatorDefinition<?, ?, ?>> operators;
    private final List<TransformationDefinition<?>> prefixes;
    private final List<TransformationDefinition<?>> postfixes;
    private final ConversionResolver conversions = new ConversionResolver();

    public Compiler(Grammar<C> grammar) {
        Objects.requireNonNull(grammar, "grammar");
        List<OperandDefinition<C>> operands = new ArrayList<>();
        for (TypeLiteral<?> literal : grammar.literals()) {
            operands.add(literalDefinition(literal));
        }
        for (RuntimeValue<C> runtimeValue : grammar.runtimeValues()) {
            operands.add(runtimeDefinition(runtimeValue));
        }
        this.operands = List.copyOf(operands);
        List<OperatorDefinition<?, ?, ?>> operators = new ArrayList<>();
        for (Operation<?, ?, ?> operation : grammar.operations()) {
            operators.add(operatorDefinition(operation));
        }
        this.operators = List.copyOf(operators);
        List<TransformationDefinition<?>> prefixes = new ArrayList<>();
        List<TransformationDefinition<?>> postfixes = new ArrayList<>();
        for (Transformation<?> transformation : grammar.transformations()) {
            var definition = transformationDefinition(transformation);
            switch (transformation.position()) {
                case PREFIX -> prefixes.add(definition);
                case POSTFIX -> postfixes.add(definition);
            }
        }
        this.prefixes = List.copyOf(prefixes);
        this.postfixes = List.copyOf(postfixes);
        grammar.implicitConversions().forEach(conversions::register);
    }

    public static <C> Compiler<C> of(Grammar<C> grammar) {
        return new Compiler<>(grammar);
    }

    /**
     * Compiles the entire source and verifies its declared result type before returning.
     * @throws DslCompilationException if parsing, binding, or type resolution fails
     * @throws InvalidGrammarException if a registered definition violates its contract
     */
    public <T> Function<C, T> compile(String source, TypeToken<T> expectedType) throws DslCompilationException {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(expectedType, "expectedType");
        Session session = new Session(source);
        Node<C, ?> root = session.expression(Long.MIN_VALUE);
        session.skipWhitespace();
        if (session.cursor != source.length()) {
            throw new UnexpectedTokenException(source, session.cursor, session.cursor + 1, List.of("operator", "end of expression"), null);
        }
        Specialization<C> resolved = specialize(root, expectedType);
        if (resolved == null) {
            throw new IncompatibleTypesException(source, root.start(), root.end(), List.of(root.type()),
                    List.of(List.of(expectedType)), List.of());
        }
        Node<C, T> node = castNode(resolved.node());
        return node::evaluate;
    }

    public <T> Function<C, T> compile(String source, Class<T> expectedType) throws DslCompilationException {
        return compile(source, TypeToken.of(expectedType));
    }

    private <T> OperandDefinition<C> literalDefinition(TypeLiteral<T> literal) {
        TypeToken<T> type = Objects.requireNonNull(literal.type(), "literal.type");
        Pattern pattern = Objects.requireNonNull(literal.pattern(), "literal.pattern");
        return new OperandDefinition<>(
                pattern, new DefinitionSignature(DefinitionSignature.Kind.LITERAL, pattern, List.of(), type),
                (source, start, end) -> new Node.Literal<>(type, start, end, literal.parse(source.substring(start, end))));
    }

    private OperandDefinition<C> runtimeDefinition(RuntimeValue<C> value) {
        Pattern pattern = Objects.requireNonNull(value.pattern(), "runtimeValue.pattern");
        return new OperandDefinition<>(
                pattern, new DefinitionSignature(DefinitionSignature.Kind.RUNTIME_VALUE, pattern, List.of(), null),
                (source, start, end) -> boundRuntime(
                        Objects.requireNonNull(value.bind(source.substring(start, end)), "runtimeValue.bound"), start, end));
    }

    private <T> Node<C, T> boundRuntime(RuntimeValue.Bound<C, T> value, int start, int end) {
        return new Node.Runtime<>(value.type(), start, end, value::compute);
    }

    private static <A, B, R> OperatorDefinition<A, B, R> operatorDefinition(Operation<A, B, R> operation) {
        return new OperatorDefinition<>(
                Objects.requireNonNull(operation.pattern(), "operation.pattern"),
                Objects.requireNonNull(operation.aType(), "operation.aType"),
                Objects.requireNonNull(operation.bType(), "operation.bType"),
                Objects.requireNonNull(operation.type(), "operation.type"),
                operation.precedence(), operation);
    }

    private static boolean moreSpecific(OperatorDefinition<?, ?, ?> first, OperatorDefinition<?, ?, ?> second) {
        return second.aType().isAssignableFrom(first.aType()) && second.bType().isAssignableFrom(first.bType())
                && !(first.aType().isAssignableFrom(second.aType()) && first.bType().isAssignableFrom(second.bType()));
    }

    private static <A> TransformationDefinition<A> transformationDefinition(Transformation<A> transformation) {
        return new TransformationDefinition<>(
                Objects.requireNonNull(transformation.pattern(), "transformation.pattern"),
                Objects.requireNonNull(transformation.inputType(), "transformation.inputType"),
                transformation::bind);
    }

    @SuppressWarnings("unchecked")
    private static <C, T> Node<C, T> castNode(Node<C, ?> node) {
        // Used only after verifying assignability to the expected result or operand type.
        return (Node<C, T>) node;
    }

    /** Returns the adapted expression and the number of conversions inserted at this use site. */
    private Specialization<C> specialize(Node<C, ?> node, TypeToken<?> expected) {
        if (node instanceof Node.Vector<?, ?>) {
            // The input node already fixes the context type to C.
            @SuppressWarnings("unchecked")
            Node.Vector<C, ?> vector = (Node.Vector<C, ?>) node;
            TypeToken<?> resolved = vector.type().specializeList(expected);
            if (expected.isAssignableFrom(resolved)) {
                return specializeVector(vector, resolved.listElementType());
            }
        } else if (expected.isAssignableFrom(node.type())) {
            return new Specialization<>(node, 0);
        }

        var conversion = conversions.resolve(node.type(), expected);
        return conversion == null ? null : new Specialization<>(convert(node, conversion), 1);
    }

    private <S, T> Node<C, T> convert(Node<C, ?> node, ImplicitConversion<S, T> conversion) {
        return new Node.Transformation<>(conversion.targetType(), node.start(), node.end(),
                castNode(node), conversion);
    }

    private <T> Specialization<C> specializeVector(Node.Vector<C, ?> vector, TypeToken<T> elementType) {
        List<Node<C, T>> elements = new ArrayList<>();
        int conversions = 0;
        for (Node<C, ?> element : vector.elements()) {
            Specialization<C> resolved = specialize(element, elementType);
            if (resolved == null) return null;
            elements.add(castNode(resolved.node()));
            conversions += resolved.conversions();
        }
        return new Specialization<>(new Node.Vector<>(elementType.listType(), vector.start(), vector.end(), elements),
                conversions);
    }

    private record Specialization<C>(Node<C, ?> node, int conversions) {}

    @FunctionalInterface
    private interface OperandBinder<C> {
        Node<C, ?> bind(String source, int start, int end);
    }

    private record OperandDefinition<C>(Pattern pattern, DefinitionSignature signature, OperandBinder<C> binder) {}


    private record OperatorDefinition<A, B, R>(
            Pattern pattern, TypeToken<A> aType, TypeToken<B> bType, TypeToken<R> type,
            int precedence, BiFunction<A, B, R> compute) {}

    private record TransformationDefinition<A>(
            Pattern pattern, TypeToken<A> inputType, Function<String, Transformation.Bound<A, ?>> binder) {}

    private static DefinitionSignature signature(Object definition) {
        if (definition instanceof OperandDefinition<?> operand) return operand.signature();
        if (definition instanceof OperatorDefinition<?, ?, ?> operator) {
            return new DefinitionSignature(DefinitionSignature.Kind.OPERATOR, operator.pattern(),
                    List.of(operator.aType(), operator.bType()), operator.type());
        }
        if (definition instanceof TransformationDefinition<?> transformation) {
            return new DefinitionSignature(DefinitionSignature.Kind.TRANSFORMATION, transformation.pattern(),
                    List.of(transformation.inputType()), null);
        }
        throw new IllegalArgumentException("Unknown definition kind");
    }

    private static List<DefinitionSignature> signatures(List<?> definitions) {
        return definitions.stream().map(Compiler::signature).toList();
    }

    private record Match<D>(int length, List<D> definitions) {}

    private final class Session {

        private final String source;
        private int cursor;

        private Session(String source) {
            this.source = source;
        }

        private boolean atTerminator() {
            return cursor == source.length() || source.charAt(cursor) == ')'
                    || source.charAt(cursor) == ']' || source.charAt(cursor) == ',';
        }

        private Node<C, ?> expression(long minPrecedence) throws DslCompilationException {
            Node<C, ?> left = operand();
            while (true) {
                skipWhitespace();
                if (atTerminator()) {
                    return left;
                }
                Match<OperatorDefinition<?, ?, ?>> match = match(operators, OperatorDefinition::pattern);
                if (match == null) {
                    return left;
                }
                int precedence = match.definitions().getFirst().precedence();
                for (OperatorDefinition<?, ?, ?> definition : match.definitions()) {
                    if (definition.precedence() != precedence) {
                        throw new InvalidGrammarException(source, cursor, cursor + match.length(), signatures(match.definitions()),
                                match.definitions().stream().map(OperatorDefinition::precedence).toList());
                    }
                }
                if (precedence < minPrecedence) {
                    return left;
                }
                int operatorStart = cursor;
                cursor += match.length();
                // Widen before adding so Integer.MAX_VALUE precedence remains left-associative.
                Node<C, ?> right = expression((long) precedence + 1);
                left = operation(match, operatorStart, left, right);
            }
        }

        private Node<C, ?> operand() throws DslCompilationException {
            skipWhitespace();
            int start = cursor;
            if (atTerminator()) {
                throw new UnexpectedTokenException(source, cursor, Math.min(cursor + 1, source.length()),
                        List.of("operand"), null);
            }
            if (source.charAt(cursor) == '[') {
                return applyPostfixes(vector());
            }
            if (source.charAt(cursor) == '(') {
                cursor++;
                Node<C, ?> nested = expression(Long.MIN_VALUE);
                skipWhitespace();
                if (cursor == source.length() || source.charAt(cursor) != ')') {
                    throw new UnexpectedTokenException(source, cursor, Math.min(cursor + 1, source.length()),
                            List.of(")"), start);
                }
                cursor++;
                return applyPostfixes(nested.withSpan(start, cursor));
            }
            Match<OperandDefinition<C>> match = match(operands, OperandDefinition::pattern);
            Match<TransformationDefinition<?>> prefix = match(prefixes, TransformationDefinition::pattern);
            if (prefix != null) {
                if (match != null && prefix.length() == match.length()) {
                    List<DefinitionSignature> candidates = new ArrayList<>(signatures(match.definitions()));
                    candidates.addAll(signatures(prefix.definitions()));
                    throw new AmbiguousOperandException(source, start, start + match.length(), candidates);
                }
                if (match == null || prefix.length() > match.length()) {
                    cursor += prefix.length();
                    return transformation(prefix, start, operand());
                }
            }
            if (match == null) {
                int end = start + 1;
                while (end < source.length() && !Character.isWhitespace(source.charAt(end))
                        && "()[],+*%=!<>&|".indexOf(source.charAt(end)) < 0) end++;
                throw new UnresolvedOperandException(source, start, end);
            }
            if (match.definitions().size() != 1) {
                throw new AmbiguousOperandException(source, start, start + match.length(), signatures(match.definitions()));
            }
            cursor += match.length();
            return applyPostfixes(bindOperand(match.definitions().getFirst(), start, cursor));
        }

        private Node<C, ?> applyPostfixes(Node<C, ?> subject) throws DslCompilationException {
            if (postfixes.isEmpty()) return subject;
            while (true) {
                skipWhitespace();
                if (atTerminator()) return subject;
                var postfix = match(postfixes, TransformationDefinition::pattern);
                if (postfix == null) return subject;

                // Choose syntax before overloads. A longer infix belongs to expression().
                var infix = match(operators, OperatorDefinition::pattern);
                if (infix != null) {
                    if (infix.length() > postfix.length()) return subject;
                    if (infix.length() == postfix.length()) {
                        List<DefinitionSignature> candidates = new ArrayList<>(signatures(infix.definitions()));
                        candidates.addAll(signatures(postfix.definitions()));
                        throw new AmbiguousOperatorException(source, cursor, cursor + postfix.length(),
                                List.of(subject.type()), candidates);
                    }
                }
                int start = cursor;
                cursor += postfix.length();
                subject = transformation(postfix, start, subject);
            }
        }

        private Node<C, ?> vector() throws DslCompilationException {
            int start = cursor++;
            skipWhitespace();
            if (cursor < source.length() && source.charAt(cursor) == ']') {
                cursor++;
                return bindVector(TypeToken.commonParent(List.of()), start, cursor, List.of());
            }
            List<Node<C, ?>> elements = new ArrayList<>();
            while (true) {
                elements.add(expression(Long.MIN_VALUE));
                skipWhitespace();
                if (cursor < source.length() && source.charAt(cursor) == ']') {
                    cursor++;
                    return bindVector(
                            TypeToken.commonParent(elements.stream().map(Node::type).toList()),
                            start,
                            cursor,
                            elements
                    );
                }
                if (cursor == source.length() || source.charAt(cursor) != ',') {
                    throw new UnexpectedTokenException(source, cursor, Math.min(cursor + 1, source.length()),
                            List.of(",", "]"), start);
                }
                cursor++;
            }
        }

        private <T> Node<C, List<T>> bindVector(TypeToken<T> elementType, int start, int end,
                List<Node<C, ?>> elements) {
            List<Node<C, T>> typed = elements.stream().map(element -> Compiler.<C, T>castNode(element)).toList();
            return new Node.Vector<>(elementType.listType(), start, end, typed);
        }

        private Node<C, ?> bindOperand(OperandDefinition<C> definition, int start, int end) throws DslCompilationException {
            try {
                return definition.binder().bind(source, start, end);
            } catch (RuntimeException exception) {
                throw new OperandBindingException(source, start, end, definition.signature(), exception);
            }
        }

        private Node<C, ?> operation(
                Match<OperatorDefinition<?, ?, ?>> match,
                int start,
                Node<C, ?> left,
                Node<C, ?> right
        ) throws DslCompilationException {
            List<OperatorDefinition<?, ?, ?>> compatible = new ArrayList<>();
            int end = start + match.length();
            int fewestConversions = Integer.MAX_VALUE;
            for (OperatorDefinition<?, ?, ?> definition : match.definitions()) {
                Specialization<C> lhs = specialize(left, definition.aType());
                Specialization<C> rhs = specialize(right, definition.bType());
                if (lhs == null || rhs == null) continue;
                int conversions = lhs.conversions() + rhs.conversions();
                if (conversions < fewestConversions) {
                    compatible.clear();
                    fewestConversions = conversions;
                }
                if (conversions == fewestConversions) {
                    compatible.add(definition);
                }
            }
            if (compatible.isEmpty()) {
                List<DefinitionSignature> candidates = signatures(match.definitions());
                throw new IncompatibleTypesException(source, start, end, List.of(left.type(), right.type()),
                        candidates.stream().map(DefinitionSignature::operandTypes).toList(), candidates);
            }
            List<OperatorDefinition<?, ?, ?>> best = compatible.stream()
                    .filter(candidate -> compatible.stream().noneMatch(other -> moreSpecific(other, candidate)))
                    .toList();
            if (best.size() != 1) {
                throw new AmbiguousOperatorException(source, start, end, List.of(left.type(), right.type()), signatures(best));
            }
            return bindOperation(best.getFirst(), left, right);
        }

        private <A, B, R> Node<C, R> bindOperation(OperatorDefinition<A, B, R> definition,
                Node<C, ?> left, Node<C, ?> right) {
            Node<C, A> lhs = castNode(specialize(left, definition.aType()).node());
            Node<C, B> rhs = castNode(specialize(right, definition.bType()).node());
            return new Node.Operation<>(definition.type(), left.start(), right.end(), lhs, rhs, definition.compute());
        }

        private Node<C, ?> transformation(Match<TransformationDefinition<?>> match, int start,
                Node<C, ?> subject) throws DslCompilationException {
            List<TransformationDefinition<?>> compatible = new ArrayList<>();
            int fewestConversions = Integer.MAX_VALUE;
            for (TransformationDefinition<?> definition : match.definitions()) {
                Specialization<C> input = specialize(subject, definition.inputType());
                if (input == null) continue;
                if (input.conversions() < fewestConversions) {
                    compatible.clear();
                    fewestConversions = input.conversions();
                }
                if (input.conversions() == fewestConversions) {
                    compatible.add(definition);
                }
            }
            List<TransformationDefinition<?>> best = compatible.stream().filter(candidate -> compatible.stream()
                    .noneMatch(other -> candidate.inputType().isAssignableFrom(other.inputType())
                            && !other.inputType().isAssignableFrom(candidate.inputType()))).toList();
            if (best.isEmpty()) {
                List<DefinitionSignature> candidates = signatures(match.definitions());
                throw new IncompatibleTypesException(source, start, start + match.length(), List.of(subject.type()),
                        candidates.stream().map(DefinitionSignature::operandTypes).toList(), candidates);
            }
            if (best.size() != 1) {
                throw new AmbiguousTransformationException(source, start, start + match.length(), List.of(subject.type()), signatures(best));
            }
            return bindTransformation(best.getFirst(), start, start + match.length(), subject);
        }

        private <A> Node<C, ?> bindTransformation(TransformationDefinition<A> definition, int start, int end,
                Node<C, ?> subject) throws OperandBindingException {
            Node<C, A> input = castNode(specialize(subject, definition.inputType()).node());
            try {
                var bound = Objects.requireNonNull(definition.binder().apply(source.substring(start, end)), "transformation.bound");
                return boundTransformation(bound, input, Math.min(start, subject.start()), Math.max(end, subject.end()));
            } catch (RuntimeException exception) {
                throw new OperandBindingException(source, start, end, signature(definition), exception);
            }
        }

        private <A, R> Node<C, R> boundTransformation(Transformation.Bound<A, R> bound, Node<C, A> input,
                int start, int end) {
            return new Node.Transformation<>(bound.type(), start, end, input, bound::compute);
        }

        private <D> Match<D> match(List<D> definitions, Function<D, Pattern> pattern) throws DslCompilationException {
            Slice remaining = Slice.of(source, cursor);
            int longest = 0;
            List<D> matches = new ArrayList<>();
            for (D definition : definitions) {
                int length;
                try {
                    length = pattern.apply(definition).match(remaining);
                } catch (RuntimeException exception) {
                    throw new PatternEvaluationException(source, cursor, cursor, signature(definition), exception);
                }
                if (length > remaining.length()) {
                    throw new InvalidGrammarException(source, cursor, source.length(), signature(definition), length);
                }
                if (length > 0 && length >= longest) {
                    if (length > longest) {
                        matches.clear();
                        longest = length;
                    }
                    matches.add(definition);
                }
            }
            return longest == 0 ? null : new Match<>(longest, matches);
        }

        private void skipWhitespace() {
            while (cursor < source.length() && Character.isWhitespace(source.charAt(cursor))) {
                cursor++;
            }
        }

    }
}
