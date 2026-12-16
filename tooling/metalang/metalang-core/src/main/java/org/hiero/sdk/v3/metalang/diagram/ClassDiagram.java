package org.hiero.sdk.v3.metalang.diagram;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.hiero.sdk.v3.metalang.ast.Declaration;
import org.hiero.sdk.v3.metalang.ast.EnumValue;
import org.hiero.sdk.v3.metalang.ast.Field;
import org.hiero.sdk.v3.metalang.ast.Method;
import org.hiero.sdk.v3.metalang.ast.Parameter;
import org.hiero.sdk.v3.metalang.ast.SchemaFile;
import org.hiero.sdk.v3.metalang.ast.TypeParameter;
import org.hiero.sdk.v3.metalang.ast.TypeRef;

/**
 * Renders the class diagram of a spec file: a Mermaid {@code classDiagram} of the types the file declares.
 *
 * <p>The diagram is derived from the API schema alone, so that it can be regenerated and checked
 * ({@code doc.class-diagram}). It shows every type of the file with its fields, methods and enum values, the
 * inheritance (also from types of other files) and the fields that refer to another type of the same file. Functions
 * and constants of the namespace are not shown. The output is deterministic: declaration order, one line per element.
 *
 * <p>Notation: a nullable field or return type ends with {@code ?}, a varargs parameter with {@code ...}, a static
 * method with Mermaid's {@code $}; type arguments use Mermaid's {@code ~T~}; the {@code $$} prefix of type parameters
 * is dropped. An enum shows at most {@value #MAX_ENUM_VALUES} values.
 */
public final class ClassDiagram {

    /** The first line of every generated diagram after {@code classDiagram}: marks it as generated. */
    public static final String GENERATED_MARKER = "%% Generated from the API schema by 'metalang diagrams'. Do not edit.";

    /** The largest number of values an enum shows; further values are summarised in one line. */
    public static final int MAX_ENUM_VALUES = 12;

    private static final String INDENT = "    ";

    private ClassDiagram() {
    }

    /**
     * Renders the diagram of the types the schema file declares.
     *
     * @param schema the parsed schema of one spec file
     * @return the Mermaid source (each line terminated by {@code \n}), or empty if the file declares no type
     */
    public static Optional<String> render(final SchemaFile schema) {
        Objects.requireNonNull(schema, "schema must not be null");
        final List<Declaration.TypeDeclaration> types = schema.types();
        if (types.isEmpty()) {
            return Optional.empty();
        }
        final Set<String> local = types.stream().map(Declaration::name).collect(Collectors.toSet());
        final StringBuilder out = new StringBuilder();
        out.append("classDiagram\n");
        out.append(INDENT).append(GENERATED_MARKER).append('\n');
        out.append(INDENT).append("direction TB\n");
        for (final Declaration.TypeDeclaration type : types) {
            out.append('\n');
            renderType(type, out);
        }
        final List<String> relations = relations(types, local);
        if (!relations.isEmpty()) {
            out.append('\n');
            relations.forEach(r -> out.append(INDENT).append(r).append('\n'));
        }
        return Optional.of(out.toString());
    }

    private static void renderType(final Declaration.TypeDeclaration type, final StringBuilder out) {
        final List<String> body = new ArrayList<>();
        stereotype(type).ifPresent(s -> body.add("<<" + s + ">>"));
        if (type instanceof Declaration.EnumType enumType) {
            final List<EnumValue> values = enumType.values();
            values.stream().limit(MAX_ENUM_VALUES).forEach(v -> body.add(v.name()));
            if (values.size() > MAX_ENUM_VALUES) {
                body.add("... " + (values.size() - MAX_ENUM_VALUES) + " more");
            }
        }
        type.fields().forEach(f -> body.add(field(f)));
        type.methods().forEach(m -> body.add(method(m)));
        out.append(INDENT).append("class ").append(type.name()).append(typeParameters(type.typeParameters()));
        if (body.isEmpty()) {
            out.append('\n');
            return;
        }
        out.append(" {\n");
        body.forEach(line -> out.append(INDENT).append(INDENT).append(line).append('\n'));
        out.append(INDENT).append("}\n");
    }

    private static Optional<String> stereotype(final Declaration.TypeDeclaration type) {
        if (type instanceof Declaration.EnumType) {
            return Optional.of("enumeration");
        }
        if (type instanceof Declaration.ComplexType complex && complex.abstraction()) {
            return Optional.of(complex.hasAnnotation("sealed") ? "sealed" : "abstraction");
        }
        return Optional.empty();
    }

    private static String field(final Field field) {
        return "+" + field.name() + ": " + type(field.type()) + (field.hasAnnotation("nullable") ? "?" : "");
    }

    private static String method(final Method method) {
        final String parameters = method.parameters().stream().map(ClassDiagram::parameter)
                .collect(Collectors.joining(", "));
        final String returnType = type(method.returnType()) + (method.hasAnnotation("nullable") ? "?" : "");
        return "+" + method.name() + "(" + parameters + ") " + returnType
                + (method.hasAnnotation("static") ? "$" : "");
    }

    private static String parameter(final Parameter parameter) {
        return parameter.name() + ": " + type(parameter.type()) + (parameter.varargs() ? "..." : "")
                + (parameter.hasAnnotation("nullable") ? "?" : "");
    }

    private static String typeParameters(final List<TypeParameter> parameters) {
        if (parameters.isEmpty()) {
            return "";
        }
        return "~" + parameters.stream().map(p -> plain(p.name())).collect(Collectors.joining(", ")) + "~";
    }

    /** The type in Mermaid notation: {@code Name~A, B~}, without the {@code $$} of type parameters. */
    static String type(final TypeRef type) {
        return switch (type) {
            case TypeRef.Named named -> named.arguments().isEmpty() ? named.name()
                    : named.name() + "~" + named.arguments().stream().map(ClassDiagram::argument)
                            .collect(Collectors.joining(", ")) + "~";
            case TypeRef.GenericParameter generic -> plain(generic.name());
            default -> plain(type.text()).replace('<', '~').replace('>', '~');
        };
    }

    private static String argument(final TypeRef.TypeArgument argument) {
        return switch (argument) {
            case TypeRef.Concrete concrete -> type(concrete.type());
            case TypeRef.Wildcard wildcard -> wildcard.upperBound() == null ? "ANY"
                    : "ANY extends " + type(wildcard.upperBound());
            case TypeRef.BoundedGeneric bounded -> plain(bounded.name()) + " extends " + type(bounded.bound());
        };
    }

    private static String plain(final String name) {
        return name.replace("$$", "");
    }

    /**
     * The relations of the diagram: inheritance ({@code Super <|-- Sub}), also from a type of another file, and the
     * fields that refer to a type of the same file ({@code Owner --> Target : field}), also inside a collection.
     */
    private static List<String> relations(final List<Declaration.TypeDeclaration> types, final Set<String> local) {
        final List<String> relations = new ArrayList<>();
        for (final Declaration.TypeDeclaration type : types) {
            for (final TypeRef supertype : type.supertypes()) {
                if (supertype instanceof TypeRef.Named named) {
                    relations.add(named.simpleName() + " <|-- " + type.name());
                }
            }
        }
        for (final Declaration.TypeDeclaration type : types) {
            for (final Field field : type.fields()) {
                final Set<String> targets = new LinkedHashSet<>();
                referencedNames(field.type(), targets);
                targets.stream().filter(local::contains)
                        .forEach(target -> relations.add(type.name() + " --> " + target + " : " + field.name()));
            }
        }
        return relations;
    }

    private static void referencedNames(final TypeRef type, final Set<String> names) {
        if (type instanceof TypeRef.Named named) {
            if (!named.isQualified()) {
                names.add(named.name());
            }
            for (final TypeRef.TypeArgument argument : named.arguments()) {
                switch (argument) {
                    case TypeRef.Concrete concrete -> referencedNames(concrete.type(), names);
                    case TypeRef.Wildcard wildcard -> {
                        if (wildcard.upperBound() != null) {
                            referencedNames(wildcard.upperBound(), names);
                        }
                    }
                    case TypeRef.BoundedGeneric bounded -> referencedNames(bounded.bound(), names);
                }
            }
        }
    }
}
