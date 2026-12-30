package com.kntrel.mc.underilla.config.dsl;

import com.kntrel.mc.underilla.config.dsl.exception.AmbiguousOperandException;
import com.kntrel.mc.underilla.config.dsl.exception.AmbiguousOperatorException;
import com.kntrel.mc.underilla.config.dsl.exception.AmbiguousTransformationException;
import com.kntrel.mc.underilla.config.dsl.exception.CoercionException;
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
import java.util.function.Function;

/**
 * Compiles expressions defined by a {@link Grammar} into typed functions.
 * A compiled function can be evaluated against a different context on each call.
 *
 * @param <C> the evaluation context type
 */
public final class Compiler<C> {

    private final List<OperandDefinition<C>> operands;
    private final List<OperatorDefinition> operators;
    private final List<TransformationDefinition<?>> prefixes;
    private final List<TransformationDefinition<?>> postfixes;
    private final Coercer<C> coercer;

    /**
     * Creates a compiler for the given grammar.
     *
     * @param grammar the language definitions to use
     */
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
        List<OperatorDefinition> operators = new ArrayList<>();
        for (Operation operation : grammar.operations()) {
            operators.add(new OperatorDefinition(
                    Objects.requireNonNull(operation.pattern(), "operation.pattern"), operation.precedence(), operation));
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
        this.coercer = new Coercer<>(grammar.implicitConversions());
    }

    /**
     * Creates a compiler for the given grammar.
     *
     * @param <C> the evaluation context type
     * @param grammar the language definitions to use
     * @return a compiler for the grammar
     */
    public static <C> Compiler<C> of(Grammar<C> grammar) {
        return new Compiler<>(grammar);
    }

    /**
     * Compiles an expression and checks that its result can be used as the requested type.
     *
     * @param <T> the result type
     * @param source the complete expression
     * @param expectedType the requested result type
     * @return a function that evaluates the expression against a context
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
        try {
            Node<C, T> node = castNode(coercer.coerce(root, expectedType).node());
            return node::evaluate;
        } catch (CoercionException exception) {
            throw new IncompatibleTypesException(source, root.start(), root.end(), List.of(root.type()),
                    List.of(List.of(expectedType)), List.of(), exception);
        }
    }

    /**
     * Compiles an expression whose requested result type can be represented by a class.
     *
     * @param <T> the result type
     * @param source the complete expression
     * @param expectedType the requested result class
     * @return a function that evaluates the expression against a context
     * @throws DslCompilationException if parsing, binding, or type resolution fails
     * @throws InvalidGrammarException if a registered definition violates its contract
     * @see #compile(String, TypeToken)
     */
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

    private static boolean moreSpecific(Operation.Bound<?, ?, ?> first, Operation.Bound<?, ?, ?> second) {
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

    @FunctionalInterface
    private interface OperandBinder<C> {
        Node<C, ?> bind(String source, int start, int end);
    }

    private record OperandDefinition<C>(Pattern pattern, DefinitionSignature signature, OperandBinder<C> binder) {}


    private record OperatorDefinition(Pattern pattern, int precedence, Operation operation) {}

    private record BoundOperator(Pattern pattern, Operation.Bound<?, ?, ?> bound) {}

    private record OperatorCandidate<C>(BoundOperator operator, Node<C, ?> left, Node<C, ?> right) {}

    private record TransformationDefinition<A>(
            Pattern pattern, TypeToken<A> inputType, Function<String, Transformation.Bound<A, ?>> binder) {}

    private record TransformationCandidate<C>(TransformationDefinition<?> definition, Node<C, ?> input) {}

    private static DefinitionSignature signature(Object definition) {
        if (definition instanceof OperandDefinition<?> operand) return operand.signature();
        if (definition instanceof OperatorDefinition operator) {
            return new DefinitionSignature(DefinitionSignature.Kind.OPERATOR, operator.pattern(),
                    List.of(), null);
        }
        if (definition instanceof BoundOperator operator) {
            var bound = operator.bound();
            return new DefinitionSignature(DefinitionSignature.Kind.OPERATOR, operator.pattern(),
                    List.of(bound.aType(), bound.bType()), bound.type());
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
                Match<OperatorDefinition> match = match(operators, OperatorDefinition::pattern);
                if (match == null) {
                    return left;
                }
                int precedence = match.definitions().getFirst().precedence();
                for (OperatorDefinition definition : match.definitions()) {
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
                return bindVector(TypeToken.of(Object.class), start, cursor, List.of());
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
            @SuppressWarnings("unchecked")
            TypeToken<List<T>> listType = (TypeToken<List<T>>) TypeToken.parameterized(List.class, elementType);
            return new Node.Vector<>(listType, start, end, typed);
        }

        private Node<C, ?> bindOperand(OperandDefinition<C> definition, int start, int end) throws DslCompilationException {
            try {
                return definition.binder().bind(source, start, end);
            } catch (RuntimeException exception) {
                throw new OperandBindingException(source, start, end, definition.signature(), exception);
            }
        }

        private Node<C, ?> operation(
                Match<OperatorDefinition> match,
                int start,
                Node<C, ?> left,
                Node<C, ?> right
        ) throws DslCompilationException {
            List<OperatorCandidate<C>> compatible = new ArrayList<>();
            List<BoundOperator> boundOperators = new ArrayList<>();
            int end = start + match.length();
            String matched = source.substring(start, end);
            int lowestCost = Integer.MAX_VALUE;
            CoercionException failure = null;
            for (OperatorDefinition definition : match.definitions()) {
                Operation.Bound<?, ?, ?> bound;
                try {
                    bound = definition.operation().bind(matched, left.type(), right.type());
                } catch (RuntimeException exception) {
                    throw new OperandBindingException(source, start, end, signature(definition), exception);
                }
                if (bound == null) continue;
                var operator = new BoundOperator(definition.pattern(), bound);
                boundOperators.add(operator);
                Coercer.Result<C> lhs;
                Coercer.Result<C> rhs;
                try {
                    lhs = coercer.coerce(left, bound.aType());
                    rhs = coercer.coerce(right, bound.bType());
                } catch (CoercionException exception) {
                    failure = exception;
                    continue;
                }
                int cost = lhs.cost() + rhs.cost();
                if (cost < lowestCost) {
                    compatible.clear();
                    lowestCost = cost;
                }
                if (cost == lowestCost) {
                    compatible.add(new OperatorCandidate<>(operator, lhs.node(), rhs.node()));
                }
            }
            if (compatible.isEmpty()) {
                List<DefinitionSignature> candidates = signatures(boundOperators);
                List<DefinitionSignature> definitions = candidates.isEmpty() ? signatures(match.definitions()) : candidates;
                throw new IncompatibleTypesException(source, start, end, List.of(left.type(), right.type()),
                        candidates.stream().map(DefinitionSignature::operandTypes).toList(), definitions,
                        boundOperators.size() == 1 ? failure : null);
            }
            List<OperatorCandidate<C>> best = compatible.stream()
                    .filter(candidate -> compatible.stream().noneMatch(other ->
                            moreSpecific(other.operator().bound(), candidate.operator().bound())))
                    .toList();
            if (best.size() != 1) {
                throw new AmbiguousOperatorException(source, start, end, List.of(left.type(), right.type()),
                        best.stream().map(candidate -> signature(candidate.operator())).toList());
            }
            var selected = best.getFirst();
            return boundOperation(selected.operator().bound(), selected.left(), selected.right());
        }

        private <A, B, R> Node<C, R> boundOperation(Operation.Bound<A, B, R> bound,
                Node<C, ?> left, Node<C, ?> right) {
            return new Node.Operation<>(bound.type(), left.start(), right.end(), castNode(left), castNode(right), bound.compute());
        }

        private Node<C, ?> transformation(Match<TransformationDefinition<?>> match, int start,
                Node<C, ?> subject) throws DslCompilationException {
            List<TransformationCandidate<C>> compatible = new ArrayList<>();
            int lowestCost = Integer.MAX_VALUE;
            CoercionException failure = null;
            for (TransformationDefinition<?> definition : match.definitions()) {
                Coercer.Result<C> input;
                try {
                    input = coercer.coerce(subject, definition.inputType());
                } catch (CoercionException exception) {
                    failure = exception;
                    continue;
                }
                if (input.cost() < lowestCost) {
                    compatible.clear();
                    lowestCost = input.cost();
                }
                if (input.cost() == lowestCost) {
                    compatible.add(new TransformationCandidate<>(definition, input.node()));
                }
            }
            List<TransformationCandidate<C>> best = compatible.stream().filter(candidate -> compatible.stream()
                    .noneMatch(other -> candidate.definition().inputType().isAssignableFrom(other.definition().inputType())
                            && !other.definition().inputType().isAssignableFrom(candidate.definition().inputType()))).toList();
            if (best.isEmpty()) {
                List<DefinitionSignature> candidates = signatures(match.definitions());
                throw new IncompatibleTypesException(source, start, start + match.length(), List.of(subject.type()),
                        candidates.stream().map(DefinitionSignature::operandTypes).toList(), candidates,
                        match.definitions().size() == 1 ? failure : null);
            }
            if (best.size() != 1) {
                throw new AmbiguousTransformationException(source, start, start + match.length(), List.of(subject.type()),
                        best.stream().map(candidate -> signature(candidate.definition())).toList());
            }
            var selected = best.getFirst();
            return bindTransformation(selected.definition(), start, start + match.length(), selected.input());
        }

        private <A> Node<C, ?> bindTransformation(TransformationDefinition<A> definition, int start, int end,
                Node<C, ?> input) throws OperandBindingException {
            try {
                var bound = Objects.requireNonNull(definition.binder().apply(source.substring(start, end)), "transformation.bound");
                return boundTransformation(bound, castNode(input), Math.min(start, input.start()), Math.max(end, input.end()));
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
