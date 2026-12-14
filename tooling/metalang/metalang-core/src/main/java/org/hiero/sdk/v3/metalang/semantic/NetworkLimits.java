package org.hiero.sdk.v3.metalang.semantic;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.hiero.sdk.v3.metalang.ast.Annotation;
import org.hiero.sdk.v3.metalang.ast.Literal;
import org.hiero.sdk.v3.metalang.ast.TypeRef;

/**
 * Limits that a network configures ({@code @@configuredByNetwork(100)} or
 * {@code @@configuredByNetwork(100, "tokens.maxMetadataBytes")}): the documentation sentence that every generated SDK
 * carries for them.
 *
 * <p>Unlike {@code @@maxBytes} or {@code @@maxSize}, such a limit is not checked by the SDK: a network may change it,
 * and the network rejects a value that exceeds it. What is limited follows from the type of the annotated field or
 * parameter: the UTF-8 length of a {@code string}, the size of {@code bytes}, the number of entries of a collection
 * (or of varargs), the value of a number.
 *
 * <p>The parser appends the sentence to the documentation of the field, or to the documentation of the method for an
 * annotated parameter, so that every generator renders it without a mapping of its own.
 */
public final class NetworkLimits {

    /** The name of the annotation, without the {@code @@} prefix. */
    public static final String ANNOTATION = "configuredByNetwork";

    private NetworkLimits() {
    }

    /**
     * The documentation sentence of a limit configured by the network.
     *
     * @param annotations the annotations of the field or parameter
     * @param type        its declared type
     * @param varargs     whether it is a varargs parameter
     * @param parameter   the name of the parameter, or {@code null} for a field
     * @return the sentence, empty if there is no well-formed {@code @@configuredByNetwork} or the type has no limit
     *     of this kind (the validator reports both)
     */
    public static Optional<String> sentence(final List<Annotation> annotations, final TypeRef type,
                                            final boolean varargs, final String parameter) {
        Objects.requireNonNull(annotations, "annotations must not be null");
        Objects.requireNonNull(type, "type must not be null");
        final Optional<Annotation> annotation = annotations.stream().filter(a -> a.name().equals(ANNOTATION))
                .findFirst();
        if (annotation.isEmpty()) {
            return Optional.empty();
        }
        final List<Literal> arguments = annotation.get().arguments();
        if (arguments.isEmpty() || arguments.size() > 2
                || !(arguments.getFirst() instanceof Literal.NumberLiteral defaultValue)
                || (arguments.size() == 2 && !(arguments.get(1) instanceof Literal.StringLiteral))) {
            return Optional.empty();
        }
        final Optional<String[]> kind = kind(type, varargs);
        if (kind.isEmpty()) {
            return Optional.empty();
        }
        final String subject = parameter == null ? kind.get()[0] : kind.get()[0] + " of `" + parameter + "`";
        final String setting = arguments.size() == 2
                ? " (network setting `" + ((Literal.StringLiteral) arguments.get(1)).value() + "`)" : "";
        return Optional.of("The network limits " + subject + " to " + kind.get()[1] + "; the default is "
                + defaultValue.value().toPlainString() + setting + ".");
    }

    /**
     * Appends a sentence to a documentation comment, as a paragraph of its own.
     *
     * @param documentation the documentation, may be empty
     * @param sentence      the sentence to append
     * @return the documentation with the sentence
     */
    public static String append(final String documentation, final String sentence) {
        Objects.requireNonNull(documentation, "documentation must not be null");
        Objects.requireNonNull(sentence, "sentence must not be null");
        return documentation.isBlank() ? sentence : documentation + "\n\n" + sentence;
    }

    /**
     * Whether a limit configured by the network can apply to a type.
     *
     * @param builtin the basic data type, or {@code null} if the type is not one
     * @param varargs whether it is a varargs parameter
     * @return {@code true} for a string, bytes, a collection, varargs or an integer
     */
    public static boolean applicable(final BuiltinType builtin, final boolean varargs) {
        return varargs || (builtin != null && (builtin.category() == BuiltinType.Category.STRING
                || builtin.category() == BuiltinType.Category.BYTES || builtin.isCollection()
                || builtin.category() == BuiltinType.Category.INTEGER));
    }

    private static Optional<String[]> kind(final TypeRef type, final boolean varargs) {
        if (varargs) {
            return Optional.of(new String[] {"the number of values", "a configurable maximum"});
        }
        if (!(type instanceof TypeRef.Named named)) {
            return Optional.empty();
        }
        final Optional<BuiltinType> builtin = BuiltinType.lookup(named.name());
        if (builtin.isEmpty() || !applicable(builtin.get(), false)) {
            return Optional.empty();
        }
        return Optional.of(switch (builtin.get().category()) {
            case STRING -> new String[] {"the length", "a configurable number of UTF-8 bytes"};
            case BYTES -> new String[] {"the size", "a configurable number of bytes"};
            case INTEGER -> new String[] {"the value", "a configurable maximum"};
            default -> new String[] {"the number of entries", "a configurable maximum"};
        });
    }
}
