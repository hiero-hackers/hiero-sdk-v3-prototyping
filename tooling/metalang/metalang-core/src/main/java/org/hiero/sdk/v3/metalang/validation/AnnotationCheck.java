package org.hiero.sdk.v3.metalang.validation;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.hiero.sdk.v3.metalang.ast.Annotated;
import org.hiero.sdk.v3.metalang.ast.Annotation;
import org.hiero.sdk.v3.metalang.ast.Declaration;
import org.hiero.sdk.v3.metalang.ast.Field;
import org.hiero.sdk.v3.metalang.ast.Literal;
import org.hiero.sdk.v3.metalang.ast.Method;
import org.hiero.sdk.v3.metalang.ast.Parameter;
import org.hiero.sdk.v3.metalang.ast.SchemaFile;
import org.hiero.sdk.v3.metalang.ast.TypeRef;
import org.hiero.sdk.v3.metalang.diagnostic.DiagnosticCollector;
import org.hiero.sdk.v3.metalang.diagnostic.Rule;
import org.hiero.sdk.v3.metalang.generator.Hips;
import org.hiero.sdk.v3.metalang.semantic.BuiltinType;
import org.hiero.sdk.v3.metalang.semantic.KnownAnnotation;
import org.hiero.sdk.v3.metalang.semantic.KnownAnnotation.ElementKind;
import org.hiero.sdk.v3.metalang.semantic.NetworkLimits;
import org.hiero.sdk.v3.metalang.semantic.ResolvedType;
import org.hiero.sdk.v3.metalang.semantic.SpecModel;

/**
 * Checks annotations: known names, allowed targets, argument shapes, duplicates, compatibility of
 * validation annotations with the annotated type, and {@code @@default}/constant values.
 */
final class AnnotationCheck implements Check {

    private static final Pattern INTEGER = Pattern.compile("[0-9][0-9_]*");
    private static final Pattern SIMPLE_NAME = Pattern.compile("[a-zA-Z_][a-zA-Z0-9_]*");

    @Override
    public void run(final ValidationContext context, final DiagnosticCollector out) {
        final SpecModel model = context.model();
        for (final SchemaFile file : model.files()) {
            for (final Declaration declaration : file.declarations()) {
                switch (declaration) {
                    case Declaration.ComplexType type -> {
                        checkElement(type, type.abstraction() ? ElementKind.ABSTRACTION : ElementKind.COMPLEX_TYPE,
                                "type '" + type.name() + "'", out);
                        checkMembers(model, file, type.fields(), type.methods(), out);
                        checkRedundantThreadSafe(type, out);
                    }
                    case Declaration.EnumType enumType -> {
                        checkElement(enumType, ElementKind.ENUM, "enum '" + enumType.name() + "'", out);
                        enumType.values().forEach(v -> checkElement(v, ElementKind.ENUM_VALUE,
                                "enum value '" + v.name() + "'", out));
                        for (final Parameter attribute : enumType.attributes()) {
                            checkElement(attribute, ElementKind.PARAMETER, "enum attribute '" + attribute.name() + "'",
                                    out);
                            checkValueAnnotations(model, file, attribute, attribute.type(), attribute.varargs(), out);
                        }
                        checkMembers(model, file, enumType.fields(), enumType.methods(), out);
                        checkRedundantThreadSafe(enumType, out);
                    }
                    case Declaration.Constant constant -> {
                        checkElement(constant, ElementKind.CONSTANT, "constant '" + constant.name() + "'", out);
                        LiteralTypes.mismatch(model, file, constant.value(), constant.type(), false)
                                .ifPresent(m -> out.report(Rule.CONSTANT_VALUE_TYPE, m, constant.value().location()));
                    }
                    case Declaration.Function function -> checkMethod(model, file, function.method(),
                            ElementKind.FUNCTION, out);
                }
            }
        }
    }

    private static void checkRedundantThreadSafe(final Declaration.TypeDeclaration type,
                                                 final DiagnosticCollector out) {
        if (!type.hasAnnotation("threadSafe")) {
            return;
        }
        for (final Method method : type.methods()) {
            method.annotation("threadSafe").ifPresent(a -> out.report(Rule.ANNOTATION_REDUNDANT_THREAD_SAFE,
                    "'" + method.name() + "' is already covered by @@threadSafe on type '" + type.name() + "'",
                    a.location()));
        }
    }

    private void checkMembers(final SpecModel model, final SchemaFile file, final List<Field> fields,
                              final List<Method> methods, final DiagnosticCollector out) {
        for (final Field field : fields) {
            checkElement(field, ElementKind.FIELD, "field '" + field.name() + "'", out);
            checkValueAnnotations(model, file, field, field.type(), false, out);
            field.annotation("default").ifPresent(d -> checkDefault(model, file, field, d, out));
        }
        for (final Method method : methods) {
            checkMethod(model, file, method, ElementKind.METHOD, out);
        }
    }

    private void checkMethod(final SpecModel model, final SchemaFile file, final Method method,
                             final ElementKind kind, final DiagnosticCollector out) {
        checkElement(method, kind, "method '" + method.name() + "'", out);
        for (final Parameter parameter : method.parameters()) {
            checkElement(parameter, ElementKind.PARAMETER, "parameter '" + parameter.name() + "'", out);
            checkValueAnnotations(model, file, parameter, parameter.type(), parameter.varargs(), out);
        }
    }

    private void checkElement(final Annotated element, final ElementKind kind, final String description,
                              final DiagnosticCollector out) {
        final Set<String> seen = new HashSet<>();
        for (final Annotation annotation : element.annotations()) {
            if (!seen.add(annotation.name())) {
                out.report(Rule.ANNOTATION_DUPLICATE, "@@" + annotation.name() + " is repeated on " + description,
                        annotation.location());
            }
            final Optional<KnownAnnotation> known = KnownAnnotation.byName(annotation.name());
            if (known.isEmpty()) {
                out.report(Rule.ANNOTATION_UNKNOWN, "Unknown annotation @@" + annotation.name()
                        + suggestion(annotation.name()), annotation.location());
                continue;
            }
            if (!known.get().targets().contains(kind)) {
                out.report(Rule.ANNOTATION_TARGET, "@@" + annotation.name() + " is not allowed on " + description,
                        annotation.location());
            }
            checkArguments(known.get(), annotation, out);
            if (annotation.parenthesized() && annotation.arguments().isEmpty()
                    && (known.get().arguments() == KnownAnnotation.Arguments.NONE
                    || known.get().arguments() == KnownAnnotation.Arguments.OPTIONAL_NAME)) {
                out.report(Rule.ANNOTATION_EMPTY_PARENTHESES, "Write '@@" + annotation.name() + "' instead of '@@"
                        + annotation.name() + "()'", annotation.location());
            }
        }
    }

    private static String suggestion(final String name) {
        return switch (name) {
            case "positiveValue" -> "; use @@min(1) (or @@min(0) if zero is allowed)";
            case "final" -> "; use @@finalType";
            case "optional" -> "; use @@nullable";
            default -> "";
        };
    }

    private static void checkArguments(final KnownAnnotation known, final Annotation annotation,
                                       final DiagnosticCollector out) {
        final List<Literal> args = annotation.arguments();
        final String problem = switch (known.arguments()) {
            case NONE -> args.isEmpty() ? null : "takes no arguments";
            case OPTIONAL_NAME -> args.isEmpty() || (args.size() == 1 && isSimpleName(args.getFirst()))
                    ? null : "takes at most one group name";
            case ONE_LITERAL -> args.size() == 1 ? null : "takes exactly one value";
            case ONE_NUMBER -> args.size() == 1 && args.getFirst() instanceof Literal.NumberLiteral
                    ? null : "takes exactly one number";
            case ONE_NON_NEGATIVE_INTEGER -> args.size() == 1 && args.getFirst() instanceof Literal.NumberLiteral n
                    && INTEGER.matcher(n.text()).matches() ? null : "takes exactly one non-negative integer";
            case ONE_POSITIVE_INTEGER -> args.size() == 1 && args.getFirst() instanceof Literal.NumberLiteral n
                    && INTEGER.matcher(n.text()).matches() && n.value().signum() > 0
                    ? null : "takes exactly one positive integer";
            case ONE_STRING -> args.size() == 1 && args.getFirst() instanceof Literal.StringLiteral s
                    ? regexProblem(s.value()) : "takes exactly one string";
            case HIP_NUMBERS -> !args.isEmpty() && args.stream().allMatch(a -> a instanceof Literal.StringLiteral s
                    && Hips.isNumber(s.value()))
                    ? null : "takes one or more HIP numbers as strings, e.g. @@hip(\"869\")";
            case NETWORK_LIMIT -> !args.isEmpty() && args.size() <= 2
                    && args.getFirst() instanceof Literal.NumberLiteral n && INTEGER.matcher(n.text()).matches()
                    && (args.size() == 1 || (args.get(1) instanceof Literal.StringLiteral setting
                    && !setting.value().isBlank()))
                    ? null : "takes a non-negative integer default and optionally the name of the network setting,"
                    + " e.g. @@configuredByNetwork(100, \"tokens.maxMetadataBytes\")";
            case NAMES -> !args.isEmpty() && args.stream().allMatch(a -> a instanceof Literal.NameLiteral)
                    ? null : "takes one or more names";
            case AT_LEAST_TWO_NAMES -> args.size() >= 2 && args.stream().allMatch(AnnotationCheck::isSimpleName)
                    ? null : "takes two or more field names";
        };
        if (problem != null) {
            out.report(Rule.ANNOTATION_ARGUMENTS, "@@" + annotation.name() + " " + problem, annotation.location());
            return;
        }
        final Set<String> seen = new HashSet<>();
        for (final Literal argument : args) {
            if (!seen.add(argument.text())) {
                out.report(Rule.ANNOTATION_ARGUMENTS, "@@" + annotation.name() + " lists '" + argument.text()
                        + "' twice", argument.location());
            }
        }
    }

    private static boolean isSimpleName(final Literal literal) {
        return literal instanceof Literal.NameLiteral name && SIMPLE_NAME.matcher(name.text()).matches();
    }

    private static String regexProblem(final String regex) {
        try {
            Pattern.compile(regex);
            return null;
        } catch (final PatternSyntaxException e) {
            return "has an invalid regular expression: " + e.getDescription();
        }
    }

    private static final List<List<String>> BOUND_PAIRS = List.of(
            List.of("min", "max"), List.of("minLength", "maxLength"), List.of("minSize", "maxSize"));

    private static void checkContradictoryBounds(final Annotated element, final DiagnosticCollector out) {
        for (final List<String> pair : BOUND_PAIRS) {
            final Optional<BigDecimal> lower = numericArgument(element, pair.get(0));
            final Optional<BigDecimal> upper = numericArgument(element, pair.get(1));
            if (lower.isPresent() && upper.isPresent() && lower.get().compareTo(upper.get()) > 0) {
                out.report(Rule.ANNOTATION_CONTRADICTORY_BOUNDS, "@@" + pair.get(0) + "(" + lower.get().toPlainString()
                        + ") is greater than @@" + pair.get(1) + "(" + upper.get().toPlainString() + ")",
                        element.annotation(pair.get(0)).orElseThrow().location());
            }
        }
        // @@multipleOf with bounds: at least one multiple must lie between them
        final Optional<BigDecimal> multiple = numericArgument(element, "multipleOf").filter(m -> m.signum() > 0);
        final Optional<BigDecimal> min = numericArgument(element, "min");
        final Optional<BigDecimal> max = numericArgument(element, "max");
        if (multiple.isPresent() && min.isPresent() && max.isPresent() && min.get().compareTo(max.get()) <= 0) {
            final BigDecimal first = min.get().divide(multiple.get(), 0, java.math.RoundingMode.CEILING)
                    .multiply(multiple.get());
            if (first.compareTo(max.get()) > 0) {
                out.report(Rule.ANNOTATION_CONTRADICTORY_BOUNDS, "no multiple of "
                        + multiple.get().toPlainString() + " lies between @@min(" + min.get().toPlainString()
                        + ") and @@max(" + max.get().toPlainString() + ")",
                        element.annotation("multipleOf").orElseThrow().location());
            }
        }
    }

    private static Optional<BigDecimal> numericArgument(final Annotated element, final String annotation) {
        return element.annotation(annotation)
                .filter(a -> a.arguments().size() == 1 && a.arguments().getFirst() instanceof Literal.NumberLiteral)
                .map(a -> ((Literal.NumberLiteral) a.arguments().getFirst()).value());
    }

    private void checkValueAnnotations(final SpecModel model, final SchemaFile file, final Annotated element,
                                       final TypeRef type, final boolean varargs, final DiagnosticCollector out) {
        checkContradictoryBounds(element, out);
        final BuiltinType builtin = varargs ? null : builtinOf(model, file, type);
        for (final Annotation annotation : element.annotations()) {
            switch (annotation.name()) {
                case "min", "max" -> {
                    if (builtin == null || !(builtin.isNumeric() || builtin.category() == BuiltinType.Category.DURATION)) {
                        out.report(Rule.ANNOTATION_VALUE_TYPE, "@@" + annotation.name()
                                + " requires a numeric type, not '" + type.text() + "'", annotation.location());
                    }
                }
                case "multipleOf" -> {
                    if (builtin == null || builtin.category() != BuiltinType.Category.INTEGER) {
                        out.report(Rule.ANNOTATION_VALUE_TYPE, "@@multipleOf requires an integer type, not '"
                                + type.text() + "'", annotation.location());
                    }
                }
                case "minLength", "maxLength" -> {
                    if (varargs || builtin == null || builtin.category() != BuiltinType.Category.STRING) {
                        out.report(Rule.ANNOTATION_VALUE_TYPE, "@@" + annotation.name()
                                + " requires a string type, not '" + describe(type, varargs) + "'"
                                + (isSized(builtin, varargs) ? "; use @@" + annotation.name().replace("Length", "Size")
                                : ""), annotation.location());
                    }
                }
                case "maxBytes" -> {
                    // the UTF-8 length of a string; a bytes value or a collection has @@maxSize
                    if (varargs || builtin == null || builtin.category() != BuiltinType.Category.STRING) {
                        out.report(Rule.ANNOTATION_VALUE_TYPE, "@@maxBytes requires a string type, not '"
                                + describe(type, varargs) + "'" + (isSized(builtin, varargs) ? "; use @@maxSize" : ""),
                                annotation.location());
                    }
                }
                case "minSize", "maxSize" -> {
                    if (!isSized(builtin, varargs)) {
                        out.report(Rule.ANNOTATION_VALUE_TYPE, "@@" + annotation.name()
                                + " requires a list, set, map, bytes or varargs type, not '" + type.text() + "'"
                                + (builtin != null && builtin.category() == BuiltinType.Category.STRING
                                ? "; use @@" + annotation.name().replace("Size", "Length") : ""),
                                annotation.location());
                    }
                }
                case NetworkLimits.ANNOTATION -> {
                    if (!NetworkLimits.applicable(builtin, varargs)) {
                        out.report(Rule.ANNOTATION_VALUE_TYPE, "@@configuredByNetwork requires a string, bytes,"
                                + " list, set, map, varargs or integer type, not '" + describe(type, varargs) + "'",
                                annotation.location());
                    }
                    for (final String fixed : List.of("max", "maxLength", "maxBytes", "maxSize")) {
                        if (element.annotation(fixed).isPresent()) {
                            out.report(Rule.ANNOTATION_CONTRADICTORY_BOUNDS, "@@configuredByNetwork and @@" + fixed
                                    + " both limit the value; a limit the network configures is not fixed with @@"
                                    + fixed, annotation.location());
                        }
                    }
                }
                case "pattern", "urlPattern" -> {
                    if (builtin == null || builtin.category() != BuiltinType.Category.STRING) {
                        out.report(Rule.ANNOTATION_VALUE_TYPE, "@@" + annotation.name()
                                + " requires a string type, not '" + type.text() + "'", annotation.location());
                    }
                }
                default -> {
                    // not a validation annotation
                }
            }
        }
    }

    private static boolean isSized(final BuiltinType builtin, final boolean varargs) {
        return varargs || (builtin != null && (builtin.isCollection() || builtin.category() == BuiltinType.Category.BYTES));
    }

    private static String describe(final TypeRef type, final boolean varargs) {
        return type.text() + (varargs ? "..." : "");
    }

    private static BuiltinType builtinOf(final SpecModel model, final SchemaFile file, final TypeRef type) {
        if (type instanceof TypeRef.Named named && model.resolve(file, named) instanceof ResolvedType.Builtin builtin) {
            return builtin.type();
        }
        return null;
    }

    private static void checkDefault(final SpecModel model, final SchemaFile file, final Field field,
                                     final Annotation annotation, final DiagnosticCollector out) {
        if (annotation.arguments().size() != 1) {
            return;
        }
        final Literal value = annotation.arguments().getFirst();
        final Optional<String> mismatch = LiteralTypes.mismatch(model, file, value, field.type(),
                field.hasAnnotation("nullable"));
        if (mismatch.isPresent()) {
            out.report(Rule.DEFAULT_VALUE_TYPE, "@@default of '" + field.name() + "': " + mismatch.get(),
                    annotation.location());
            return;
        }
        LiteralTypes.constraintViolation(value, field).ifPresent(v -> out.report(Rule.VALUE_CONSTRAINT_VIOLATION,
                "@@default of '" + field.name() + "': " + v, annotation.location()));
    }
}
