package org.hiero.sdk.v3.metalang.generator.java;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.hiero.sdk.v3.metalang.generator.GeneratedFile;
import org.hiero.sdk.v3.metalang.generator.GenerationException;
import org.hiero.sdk.v3.metalang.model.FieldDefinition;
import org.hiero.sdk.v3.metalang.model.LinkedModel;
import org.hiero.sdk.v3.metalang.model.ParameterDefinition;
import org.hiero.sdk.v3.metalang.model.TypeDefinition;
import org.hiero.sdk.v3.metalang.tck.Binding;
import org.hiero.sdk.v3.metalang.tck.TckBindings;
import org.hiero.sdk.v3.metalang.tck.TckSpecifications;
import org.jspecify.annotations.Nullable;

/**
 * Generates the Java TCK server (see {@code docs/runbooks/tck-binding.md}) as two Maven projects:
 * <ul>
 *   <li>{@code contract}: the contract with the hand-written runtime ({@link JavaTckContractGenerator}), derived from
 *       the converter catalogue;</li>
 *   <li>{@code server}: one class per bindings file whose methods build the request from the JSON parameters, execute
 *       it and convert the receipt or response into the JSON result, plus the main class. It is compiled against the
 *       generated API and the contract only; the runtime ({@code tck/runtime/java}, artifact
 *       {@value #RUNTIME_ARTIFACT}) implements the contract, is found with the {@code ServiceLoader} and is a runtime
 *       dependency.</li>
 * </ul>
 * Every method of a binding is derived from the binding and the spec model only.
 */
public final class JavaTckGenerator {

    /** The package of the generated TCK server. */
    static final String PACKAGE = "org.hiero.tck.server";

    /** The Maven artifact of the runtime. */
    static final String RUNTIME_ARTIFACT = "hiero-sdk-tck-runtime";

    /** The directory of the server project in the output. */
    static final String DIRECTORY = "server";

    /** The classes of the contract the generated server uses. */
    private static final List<String> CONTRACT_CLASSES = List.of("Converters", "Handler", "Session", "Source",
            "TckRuntime", "TckServer");

    private static final String INDENT = "    ";
    private static final String SOURCE_ROOT = DIRECTORY + "/src/main/java/" + PACKAGE.replace('.', '/') + "/";

    private final JavaGenerator generator;

    /**
     * Creates a generator.
     *
     * @param config the configuration of the generated API (group ID, version)
     */
    public JavaTckGenerator(final JavaGeneratorConfig config) {
        this.generator = new JavaGenerator(Objects.requireNonNull(config, "config must not be null"));
    }

    /**
     * Generates the contract and the TCK server.
     *
     * @param model    the linked model of the specs
     * @param bindings the resolved bindings (must be free of errors)
     * @return the generated files, sorted by path ({@code contract/...} and {@code server/...})
     * @throws GenerationException if a bound type is not part of the generated Java API
     */
    public List<GeneratedFile> generate(final LinkedModel model, final TckBindings.Bindings bindings) {
        Objects.requireNonNull(model, "model must not be null");
        Objects.requireNonNull(bindings, "bindings must not be null");
        if (bindings.hasErrors()) {
            throw new GenerationException(bindings.diagnostics().stream().map(Object::toString).toList());
        }
        final JavaContext context = generator.context(model);
        final List<String> artifactIds = generator.artifactIds(model);
        final List<String> problems = new ArrayList<>();
        final List<GeneratedFile> files = new ArrayList<>();
        try {
            files.addAll(JavaTckContractGenerator.generate(context, artifactIds, generator.config()));
        } catch (final JavaTypes.UnsupportedTypeException | IllegalStateException e) {
            problems.add("contract: " + e.getMessage());
        }
        final List<String> classes = new ArrayList<>();
        bindings.bindings().stream().collect(Collectors.groupingBy(TckBindings.Resolved::file,
                java.util.TreeMap::new, Collectors.toList())).forEach((file, resolved) -> {
                    final String className = className(file);
                    classes.add(className);
                    try {
                        files.add(bindingsClass(className, file, resolved, context));
                    } catch (final JavaTypes.UnsupportedTypeException | IllegalStateException e) {
                        problems.add(file + ": " + e.getMessage());
                    }
                });
        try {
            files.add(commonClass(bindings.common(), context));
        } catch (final JavaTypes.UnsupportedTypeException | IllegalStateException e) {
            problems.add("common transaction parameters: " + e.getMessage());
        }
        if (!problems.isEmpty()) {
            throw new GenerationException(problems);
        }
        files.add(new GeneratedFile(SOURCE_ROOT + "BindingSupport.java", JavaGenerator.annotated(
                JavaGenerator.HEADER + '\n' + "package " + PACKAGE + ";\n\n" + BINDING_SUPPORT)));
        files.add(requestsClass(context));
        files.add(mainClass(classes));
        files.add(pom(DIRECTORY, "hiero-sdk-tck", "Hiero SDK TCK server",
                "The JSON-RPC server of the Hiero SDK TCK for the Java API.", artifactIds,
                List.of(JavaTckContractGenerator.ARTIFACT), generator.config(), true));
        return files.stream().sorted().toList();
    }

    /**
     * Returns the class of a bindings file: {@code crypto-service.md} becomes {@code CryptoServiceBindings}.
     *
     * @param file the bindings file
     * @return the simple class name
     */
    static String className(final String file) {
        final String base = file.substring(file.lastIndexOf('/') + 1).replaceFirst("\\.md$", "");
        final StringBuilder name = new StringBuilder();
        for (final String part : base.split("[^A-Za-z0-9]+")) {
            if (!part.isEmpty()) {
                name.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }
        return name + "Bindings";
    }

    // --- bindings classes ----------------------------------------------------------------------------

    private static GeneratedFile bindingsClass(final String className, final String file,
                                               final List<TckBindings.Resolved> bindings, final JavaContext context) {
        final Imports imports = context.imports(PACKAGE, className);
        imports.use("java.util", "Map");
        final Map<String, List<TckBindings.Resolved>> methods = new LinkedHashMap<>();
        bindings.forEach(b -> methods.computeIfAbsent(b.binding().name(), k -> new ArrayList<>()).add(b));
        final List<String> code = new ArrayList<>();
        methods.forEach((name, variants) -> code.addAll(method(name, variants, imports, context)));
        final StringBuilder register = new StringBuilder()
                .append(INDENT).append("/// Registers the methods (and the builders of their transactions).\n")
                .append(INDENT).append("///\n")
                .append(INDENT).append("/// @param methods the methods by name\n")
                .append(INDENT).append("void register(final Map<String, Handler> methods) {\n");
        methods.forEach((name, variants) -> {
            register.append(INDENT).append(INDENT).append("methods.put(").append(JavaLiterals.quote(name))
                    .append(", this::").append(name).append(");\n");
            if (variants.getFirst().kind() == TckBindings.Kind.TRANSACTION) {
                register.append(INDENT).append(INDENT).append("requests.put(").append(JavaLiterals.quote(name))
                        .append(", this::").append(builder(name, 0)).append(");\n");
            }
        });
        register.append(INDENT).append("}\n");
        final String members = fields(className, true) + register + code.stream().map(m -> "\n" + m)
                .collect(Collectors.joining());
        contractImports(members, imports);
        final StringBuilder java = new StringBuilder(JavaGenerator.HEADER).append('\n')
                .append("package ").append(PACKAGE).append(";\n\n")
                .append(imports.render()).append('\n')
                .append("/// The TCK methods of the bindings file `").append(file).append("`.\n")
                .append("final class ").append(className).append(" {\n\n")
                .append(members)
                .append("}\n");
        return new GeneratedFile(SOURCE_ROOT + className + ".java", JavaGenerator.annotated(java.toString()));
    }

    /** The fields and the constructor: the runtime, its converters and (for the bindings) the common parameters. */
    private static String fields(final String className, final boolean common) {
        final StringBuilder java = new StringBuilder()
                .append(INDENT).append("private final TckRuntime runtime;\n")
                .append(INDENT).append("private final Converters convert;\n");
        if (common) {
            java.append(INDENT).append("private final CommonBindings common;\n")
                    .append(INDENT).append("private final Requests requests;\n");
        }
        java.append('\n')
                .append(INDENT).append("/// Creates the methods.\n")
                .append(INDENT).append("///\n")
                .append(INDENT).append("/// @param runtime  the runtime\n");
        if (common) {
            java.append(INDENT).append("/// @param common   the common transaction parameters\n")
                    .append(INDENT).append("/// @param requests the builders of the transactions of all methods\n");
        }
        java.append(INDENT).append(className).append("(final TckRuntime runtime")
                .append(common ? ", final CommonBindings common, final Requests requests" : "").append(") {\n")
                .append(INDENT).append(INDENT).append("this.runtime = runtime;\n")
                .append(INDENT).append(INDENT).append("this.convert = runtime.converters();\n");
        if (common) {
            java.append(INDENT).append(INDENT).append("this.common = common;\n")
                    .append(INDENT).append(INDENT).append("this.requests = requests;\n");
        }
        return java.append(INDENT).append("}\n\n").toString();
    }

    /** The {@code chunk} of a binding, {@code null} if it sends one transaction. */
    private static TckBindings.@Nullable Chunk chunk(final TckBindings.Resolved binding) {
        return binding.members().stream().filter(TckBindings.Chunk.class::isInstance)
                .map(TckBindings.Chunk.class::cast).findFirst().orElse(null);
    }

    /** The name of the builder of a variant (1-based), or of the method ({@code 0}). */
    private static String builder(final String method, final int variant) {
        return "build" + Character.toUpperCase(method.charAt(0)) + method.substring(1)
                + (variant > 0 ? String.valueOf(variant) : "");
    }

    /**
     * The methods of a TCK method: per variant a builder of the request and a handler; with variants also the
     * handler and the builder that select the variant.
     */
    private static List<String> method(final String name, final List<TckBindings.Resolved> variants,
                                       final Imports imports, final JavaContext context) {
        final List<String> methods = new ArrayList<>();
        final boolean single = variants.size() == 1 && variants.getFirst().binding().when() == null;
        if (!single) {
            methods.add(dispatcher(name, variants, false, imports));
            if (variants.getFirst().kind() == TckBindings.Kind.TRANSACTION) {
                methods.add(dispatcher(name, variants, true, imports));
            }
        }
        for (int i = 0; i < variants.size(); i++) {
            final int variant = single ? 0 : i + 1;
            if (variants.get(i).kind() == TckBindings.Kind.MIRROR) {
                methods.add(call(name, variants.get(i), imports));
                continue;
            }
            methods.add(handler(name, variant, variants.get(i), imports));
            methods.add(build(name, variant, variants.get(i), imports, context));
        }
        return methods;
    }

    /**
     * The handler of a call of a method of a repository of the Mirror Node client: the bound parameters (an unbound
     * one is {@code null} or, for a list, empty), the call, and the returned value as result; a page is read up to the
     * limit of {@code take}.
     */
    private static String call(final String name, final TckBindings.Resolved binding, final Imports imports) {
        final TckBindings.Call call = Objects.requireNonNull(binding.call());
        final String indent = INDENT + INDENT;
        final StringBuilder java = new StringBuilder();
        documentation(binding.binding().documentation(), java);
        java.append(INDENT).append("Object ").append(name)
                .append("(final Map<String, Object> params, final Session session) {\n");
        final StringBuilder body = new StringBuilder();
        rejectUnsupported(binding.members(), "params", body, indent);
        final List<String> arguments = new ArrayList<>();
        for (final ParameterDefinition parameter : call.method().parameters()) {
            final Optional<TckBindings.Argument> argument = binding.members().stream()
                    .filter(TckBindings.Argument.class::isInstance).map(TckBindings.Argument.class::cast)
                    .filter(a -> a.parameter().name().equals(parameter.name())).findFirst();
            final TckBindings.Collection collection = argument.map(TckBindings.Argument::collection)
                    .orElse(TckBindings.Collection.NONE);
            final String empty = parameter.type() instanceof org.hiero.sdk.v3.metalang.model.Type.BasicType basic
                    && basic.builtin().name().equals("set") ? imports.use("java.util", "Set") + ".of()"
                    : imports.use("java.util", "List") + ".of()";
            final boolean list = parameter.type() instanceof org.hiero.sdk.v3.metalang.model.Type.BasicType basic
                    && basic.builtin().category() == org.hiero.sdk.v3.metalang.semantic.BuiltinType.Category.COLLECTION;
            if (argument.isEmpty()) {
                arguments.add(list ? empty : "null");
                continue;
            }
            final String value = sources(argument.get().sources(), collection, "params", imports);
            if (list) {
                arguments.add("runtime.or(" + value + ", " + empty + ")");
            } else if (parameter.hasAnnotation("nullable")) {
                arguments.add(value);
            } else {
                arguments.add("runtime.required(" + value + ", " + JavaLiterals.quote(parameter.name()) + ")");
            }
        }
        final String invocation = "runtime.mirrorNode(session)." + JavaMembers.accessor(call.repository().name(), false)
                + "()." + JavaKeywords.identifier(call.method().name()) + "(" + String.join(", ", arguments) + ")";
        final boolean async = call.method().hasAnnotation("async");
        final String value;
        if (call.paged()) {
            final String take = binding.members().stream().filter(TckBindings.Take.class::isInstance)
                    .map(TckBindings.Take.class::cast).findFirst()
                    .map(t -> "runtime.value(params, " + imports.use("java.util", "List") + ".of(new Source<>("
                            + JavaLiterals.quote(t.path().toString()) + ", convert::int32)))")
                    .orElse("null");
            value = "runtime.items(" + (async ? invocation : imports.use("java.util.concurrent", "CompletableFuture")
                    + ".completedStage(" + invocation + ")") + ", " + take + ")";
        } else {
            value = async ? "runtime.await(" + invocation + ")" : invocation;
        }
        body.append(indent).append("final var response = ").append(value).append(";\n");
        imports.use("java.util", "LinkedHashMap");
        body.append(indent).append("final Map<String, Object> result = new LinkedHashMap<>();\n");
        results(binding.members(), "response", "result", 1, body, indent, imports);
        body.append(indent).append("return result;\n");
        return java.append(body).append(INDENT).append("}\n").toString();
    }

    /** The lookup of the sources of a parameter: the first present one wins; a constant is converted directly. */
    private static String sources(final List<TckBindings.Source> sources, final TckBindings.Collection collection,
                                  final String json, final Imports imports) {
        imports.use("java.util", "List");
        final List<String> groups = new ArrayList<>();
        List<String> current = new ArrayList<>();
        for (final TckBindings.Source source : sources) {
            // a list parameter of a call also accepts a single JSON value
            final String converter = collection == TckBindings.Collection.NONE
                    ? converter(source.converter(), collection)
                    : "json -> BindingSupport.values(json, convert::" + source.converter().id() + ")";
            if (source.path() == null) {
                if (!current.isEmpty()) {
                    groups.add("runtime.value(" + json + ", List.of(" + String.join(", ", current) + "))");
                    current = new ArrayList<>();
                }
                groups.add(apply(converter, JavaLiterals.quote(Objects.requireNonNull(source.literal()))));
                continue;
            }
            current.add("new Source<>(" + JavaLiterals.quote(String.join(".", source.path().segments())) + ", "
                    + converter + ")");
        }
        if (!current.isEmpty()) {
            groups.add("runtime.value(" + json + ", List.of(" + String.join(", ", current) + "))");
        }
        String lookup = groups.getLast();
        for (int i = groups.size() - 2; i >= 0; i--) {
            lookup = "runtime.or(" + groups.get(i) + ", " + lookup + ")";
        }
        return lookup;
    }

    /**
     * The results: every result is put into the JSON object {@code target}; a list of result objects converts every
     * element into a JSON object with its own results.
     */
    private static void results(final List<TckBindings.Member> members, final String root, final String target,
                                final int depth, final StringBuilder body, final String indent,
                                final Imports imports) {
        for (final TckBindings.Member member : members) {
            if (member instanceof TckBindings.Result result) {
                final String converter = "convert::" + result.converter().id() + "Json";
                body.append(indent).append("runtime.put(").append(target).append(", ")
                        .append(JavaLiterals.quote(result.name().toString())).append(", ")
                        .append(access(root, result.fields(), imports)).append(", ")
                        .append(result.collection() == TckBindings.Collection.NONE ? converter
                                : "values -> BindingSupport.json(values, " + converter + ")")
                        .append(");\n");
            } else if (member instanceof TckBindings.ResultList list) {
                final String element = "element" + depth;
                final String object = "object" + depth;
                imports.use("java.util", "LinkedHashMap");
                body.append(indent).append("runtime.put(").append(target).append(", ")
                        .append(JavaLiterals.quote(list.name().toString())).append(", ")
                        .append(access(root, list.fields(), imports)).append(", values")
                        .append(depth).append(" -> BindingSupport.json(values").append(depth).append(", ")
                        .append(element).append(" -> {\n");
                final String inner = indent + INDENT;
                body.append(inner).append("final Map<String, Object> ").append(object)
                        .append(" = new LinkedHashMap<>();\n");
                results(list.members(), element, object, depth + 1, body, inner, imports);
                body.append(inner).append("return ").append(object).append(";\n")
                        .append(indent).append("}));\n");
            } else if (member instanceof TckBindings.Unsupported(final Binding.Unsupported unsupported)
                    && unsupported.result()) {
                body.append(indent).append("// not provided: ").append(unsupported.name()).append(" (")
                        .append(unsupported.reason()).append(")\n");
            }
        }
    }

    /** Selects the variant by the presence of its parameter. */
    private static String dispatcher(final String name, final List<TckBindings.Resolved> variants,
                                     final boolean build, final Imports imports) {
        final String indent = INDENT + INDENT;
        final StringBuilder java = new StringBuilder();
        if (build) {
            final String transaction = imports.use(JavaNames.packageName("consensusnode.transactions"),
                    "Transaction");
            java.append(INDENT).append("/// Builds the transaction of `").append(name)
                    .append("` without sending it.\n")
                    .append(INDENT).append(transaction).append("<?, ?> ").append(builder(name, 0))
                    .append("(final Map<String, Object> params) {\n");
        } else {
            documentation(variants.getFirst().binding().documentation(), java);
            java.append(INDENT).append("Object ").append(name)
                    .append("(final Map<String, Object> params, final Session session) {\n");
        }
        boolean fallback = false;
        for (int i = 0; i < variants.size(); i++) {
            final Binding.Path when = variants.get(i).binding().when();
            final String call = (build ? builder(name, i + 1) + "(params)" : name + (i + 1) + "(params, session)");
            if (when == null) {
                java.append(indent).append("return ").append(call).append(";\n");
                fallback = true;
                break;
            }
            java.append(indent).append("if (").append(present("params", when, imports)).append(") {\n")
                    .append(indent).append(INDENT).append("return ").append(call).append(";\n")
                    .append(indent).append("}\n");
        }
        if (!fallback) {
            java.append(indent).append("return runtime.required(null, ").append(JavaLiterals.quote(variants.stream()
                    .map(v -> String.valueOf(v.binding().when())).collect(Collectors.joining(" | "))))
                    .append(");\n");
        }
        return java.append(INDENT).append("}\n").toString();
    }

    private static String present(final String json, final Binding.Path path, final Imports imports) {
        imports.use("java.util", "List");
        return "runtime.value(" + json + ", List.of(new Source<>(" + JavaLiterals.quote(path.toString())
                + ", value -> value))) != null";
    }

    /** The handler of a variant: builds the request, sends it and converts the result. */
    private static String handler(final String name, final int variant, final TckBindings.Resolved binding,
                                  final Imports imports) {
        final String indent = INDENT + INDENT;
        final StringBuilder java = new StringBuilder();
        if (variant == 0) {
            documentation(binding.binding().documentation(), java);
        } else {
            java.append(INDENT).append("/// Variant ").append(variant).append(" of `").append(name).append("`: `")
                    .append(binding.type().name().name()).append("`.\n");
        }
        java.append(INDENT).append("Object ").append(name).append(variant > 0 ? String.valueOf(variant) : "")
                .append("(final Map<String, Object> params, final Session session) {\n");
        final StringBuilder body = new StringBuilder();
        final boolean transaction = binding.kind() == TckBindings.Kind.TRANSACTION;
        final String variable = transaction ? "transaction" : "query";
        body.append(indent).append("final var ").append(variable).append(" = ").append(builder(name, variant))
                .append("(params);\n");
        final String value = transaction ? "receipt" : "response";
        final TckBindings.Chunk chunk = chunk(binding);
        if (transaction && chunk != null) {
            // one transaction per chunk, one after the other; the results are those of the last one
            final String builder = builder(name, variant);
            final TckBindings.Value contents = binding.members().stream()
                    .filter(TckBindings.Value.class::isInstance).map(TckBindings.Value.class::cast)
                    .filter(v -> v.field().name().equals(chunk.field().name())).findFirst().orElseThrow();
            imports.use("java.util", "List");
            body.setLength(0);
            body.append(indent).append("final Map<String, Object> commonParams = runtime.object(params, ")
                    .append(JavaLiterals.quote(TckSpecifications.COMMON)).append(");\n")
                    .append(indent).append("final var chunks = BindingSupport.chunks(")
                    .append(lookup(contents, "params", null, imports)).append(", ")
                    .append(lookup(new TckBindings.Value(chunk.field(), chunk.size(), TckBindings.Collection.NONE),
                            "params", null, imports)).append(", ")
                    .append(lookup(new TckBindings.Value(chunk.field(), chunk.max(), TckBindings.Collection.NONE),
                            "params", null, imports)).append(");\n")
                    .append(indent).append("var transaction = ").append(builder).append("(params, chunks.getFirst());\n")
                    .append(indent).append("common.apply(transaction, commonParams);\n")
                    .append(indent).append("var receipt = runtime.transaction(session, transaction, commonParams);\n")
                    .append(indent).append("for (int i = 1; i < chunks.size(); i++) {\n")
                    .append(indent).append(INDENT).append("transaction = ").append(builder)
                    .append("(params, chunks.get(i));\n")
                    .append(indent).append(INDENT).append("common.apply(transaction, commonParams);\n")
                    .append(indent).append(INDENT)
                    .append("receipt = runtime.transaction(session, transaction, commonParams);\n")
                    .append(indent).append("}\n");
        } else if (transaction) {
            body.append(indent).append("final Map<String, Object> commonParams = runtime.object(params, ")
                    .append(JavaLiterals.quote(TckSpecifications.COMMON)).append(");\n")
                    .append(indent).append("common.apply(transaction, commonParams);\n")
                    .append(indent)
                    .append("final var receipt = runtime.transaction(session, transaction, commonParams);\n");
        } else {
            body.append(indent).append("final var response = runtime.query(session, query);\n");
        }
        imports.use("java.util", "LinkedHashMap");
        body.append(indent).append("final Map<String, Object> result = new LinkedHashMap<>();\n");
        results(binding.members(), value, "result", 1, body, indent, imports);
        body.append(indent).append("return result;\n");
        return java.append(body).append(INDENT).append("}\n").toString();
    }

    /** The builder of a variant: the request from the JSON parameters, with its mutable attributes set. */
    private static String build(final String name, final int variant, final TckBindings.Resolved binding,
                                final Imports imports, final JavaContext context) {
        final String indent = INDENT + INDENT;
        final StringBuilder body = new StringBuilder();
        rejectUnsupported(binding.members(), "params", body, indent);
        final TckBindings.Chunk chunk = chunk(binding);
        final String request = construct(binding.type(), binding.members(), "params", null, 1, body, indent,
                imports, context, chunk);
        final String type = imports.use(JavaNames.packageName(binding.type().name().namespace()),
                binding.type().name().name());
        body.append(indent).append("final ").append(type).append(" request = ").append(request).append(";\n");
        for (final TckBindings.Member member : binding.members()) {
            if (member instanceof TckBindings.Value value && value.setter()) {
                final String local = JavaKeywords.identifier(value.field().name());
                body.append(indent).append("final var ").append(local).append(" = ")
                        .append(lookup(value, "params", null, imports)).append(";\n")
                        .append(indent).append("if (").append(local).append(" != null) {\n")
                        .append(indent).append(INDENT).append("request.")
                        .append(InterfaceGenerator.setter(value.field().name())).append('(').append(local)
                        .append(");\n")
                        .append(indent).append("}\n");
            }
        }
        body.append(indent).append("return request;\n");
        final String documentation = INDENT + "/// Builds the request of `" + name + "`"
                + (variant > 0 ? " (variant " + variant + ")" : "") + " without sending it.\n";
        if (chunk == null) {
            return documentation + INDENT + type + " " + builder(name, variant)
                    + "(final Map<String, Object> params) {\n" + body + INDENT + "}\n";
        }
        imports.use(JavaTypes.JSPECIFY, "Nullable");
        return documentation
                + INDENT + type + " " + builder(name, variant) + "(final Map<String, Object> params) {\n"
                + indent + "return " + builder(name, variant) + "(params, null);\n"
                + INDENT + "}\n\n"
                + INDENT + "/// Builds the request of `" + name + "` with `" + chunk.field().name()
                + "` set to one chunk; `null`: the whole value.\n"
                + INDENT + type + " " + builder(name, variant)
                + "(final Map<String, Object> params, final byte @Nullable [] chunk) {\n" + body + INDENT + "}\n";
    }

    /** The JSON parameters the API cannot provide are rejected if they are sent. */
    private static void rejectUnsupported(final List<TckBindings.Member> members, final String json,
                                          final StringBuilder body, final String indent) {
        for (final TckBindings.Member member : members) {
            if (member instanceof TckBindings.Unsupported(final Binding.Unsupported unsupported)
                    && !unsupported.result()) {
                final String call = "runtime.unsupported(" + json + ", " + JavaLiterals.quote(unsupported.name())
                        + ", " + JavaLiterals.quote(unsupported.reason()) + ");\n";
                if (unsupported.unless() == null) {
                    body.append(indent).append(call);
                } else {
                    // the value the API behaves like is accepted
                    final String accepted = unsupported.unless() instanceof Boolean flag
                            ? (flag ? "Boolean.TRUE" : "Boolean.FALSE") : JavaLiterals.quote((String) unsupported.unless());
                    body.append(indent).append("if (!").append(accepted).append(".equals(").append(json)
                            .append(".get(").append(JavaLiterals.quote(unsupported.name())).append("))) {\n")
                            .append(indent).append(INDENT).append(call).append(indent).append("}\n");
                }
            }
        }
    }

    /**
     * Returns the constructor call of a type from the bound values; lists of {@code each} are built by statements
     * appended to {@code body} first.
     */
    private static String construct(final TypeDefinition type, final List<TckBindings.Member> members,
                                    final String json, final @Nullable String parent, final int depth,
                                    final StringBuilder body, final String indent, final Imports imports,
                                    final JavaContext context) {
        return construct(type, members, json, parent, depth, body, indent, imports, context, null);
    }

    /**
     * The constructor call of a type; with {@code chunk} the attribute it splits takes the parameter {@code chunk}
     * of the builder when it is not {@code null}.
     */
    private static String construct(final TypeDefinition type, final List<TckBindings.Member> members,
                                    final String json, final @Nullable String parent, final int depth,
                                    final StringBuilder body, final String indent, final Imports imports,
                                    final JavaContext context, final TckBindings.@Nullable Chunk chunk) {
        if (!context.isGenerated(type.name())) {
            throw new IllegalStateException("Type '" + type.name() + "' is not part of the generated Java API");
        }
        final List<FieldDefinition> parameters = context.isClass(type.name())
                ? ClassGenerator.constructorParameters(type.fields()) : type.fields();
        final List<String> arguments = new ArrayList<>();
        for (final FieldDefinition field : parameters) {
            final Optional<TckBindings.Member> member = members.stream().filter(m -> field(m)
                    .filter(f -> f.name().equals(field.name())).isPresent()).findFirst();
            if (member.isEmpty()) {
                arguments.add(unbound(type, field, imports, context));
                continue;
            }
            arguments.add(switch (member.get()) {
                case TckBindings.Value value when chunk != null && chunk.field().name().equals(field.name()) ->
                        "chunk != null ? chunk : " + value(field, value, json, parent, imports, context);
                case TckBindings.Value value -> value(field, value, json, parent, imports, context);
                case TckBindings.Elements elements -> elements(field, elements, json, parent, depth, body, indent,
                        imports, context);
                case TckBindings.Nested nested -> nested(field, nested, json, parent, depth, body, indent, imports,
                        context);
                case TckBindings.Request request -> wrap(field, "requests.build(runtime.object(" + json + ", "
                        + JavaLiterals.quote(request.path().toString()) + "))", request.path().toString(), imports,
                        context);
                default -> throw new IllegalStateException("not an attribute: " + member.get());
            });
        }
        final String name = imports.use(JavaNames.packageName(type.name().namespace()), type.name().name());
        final String diamond = type.typeParameters().isEmpty() ? "" : "<>";
        if (arguments.size() <= 1) {
            return "new " + name + diamond + "(" + String.join(", ", arguments) + ")";
        }
        final String argumentIndent = "\n" + indent + INDENT + INDENT;
        return "new " + name + diamond + "(" + argumentIndent + String.join("," + argumentIndent, arguments) + ")";
    }

    private static Optional<FieldDefinition> field(final TckBindings.Member member) {
        return switch (member) {
            case TckBindings.Value value -> Optional.of(value.field());
            case TckBindings.Elements elements -> Optional.of(elements.field());
            case TckBindings.Nested nested -> Optional.of(nested.field());
            case TckBindings.Request request -> Optional.of(request.field());
            default -> Optional.empty();
        };
    }

    private static String unbound(final TypeDefinition type, final FieldDefinition field, final Imports imports,
                                  final JavaContext context) {
        if (field.hasAnnotation("default")) {
            return defaultValue(field, imports, context);
        }
        if (field.hasAnnotation("nullable")) {
            return "null";
        }
        throw new IllegalStateException("Required attribute '" + field.name() + "' of '" + type.name()
                + "' is not bound");
    }

    private static String defaultValue(final FieldDefinition field, final Imports imports,
                                       final JavaContext context) {
        return JavaLiterals.expression(field.annotation("default").orElseThrow().arguments().getFirst(),
                field.type(), imports, context);
    }

    /** A bound value: the first present source, then the default, {@code null} or the check that it is present. */
    private static String value(final FieldDefinition field, final TckBindings.Value value, final String json,
                                final @Nullable String parent, final Imports imports, final JavaContext context) {
        return wrap(field, lookup(value, json, parent, imports), value.sources().stream()
                .map(s -> s.path() != null ? s.path().toString() : "\"" + s.literal() + "\"")
                .collect(Collectors.joining(" | ")), imports, context);
    }

    /** A possibly absent value: the default, {@code null} or the check that it is present. */
    private static String wrap(final FieldDefinition field, final String value, final String parameters,
                               final Imports imports, final JavaContext context) {
        if (field.hasAnnotation("default")) {
            return "runtime.or(" + value + ", " + defaultValue(field, imports, context) + ")";
        }
        if (field.hasAnnotation("nullable")) {
            return value;
        }
        return "runtime.required(" + value + ", " + JavaLiterals.quote(parameters) + ")";
    }

    /**
     * The lookup of the sources: one {@code runtime.value} per JSON object, the first present one wins; a constant
     * is converted directly.
     */
    private static String lookup(final TckBindings.Value value, final String json, final @Nullable String parent,
                                 final Imports imports) {
        imports.use("java.util", "List");
        final List<String> groups = new ArrayList<>();
        String currentObject = null;
        List<String> current = new ArrayList<>();
        for (final TckBindings.Source source : value.sources()) {
            final String converter = converter(source.converter(), value.collection());
            if (source.path() == null) {
                if (!current.isEmpty()) {
                    groups.add("runtime.value(" + currentObject + ", List.of(" + String.join(", ", current) + "))");
                    current = new ArrayList<>();
                }
                currentObject = null;
                groups.add(apply(converter, JavaLiterals.quote(Objects.requireNonNull(source.literal()))));
                continue;
            }
            final String object = source.path().parent() ? Objects.requireNonNull(parent,
                    "'^' outside of 'each'") : json;
            if (!object.equals(currentObject) && !current.isEmpty()) {
                groups.add("runtime.value(" + currentObject + ", List.of(" + String.join(", ", current) + "))");
                current = new ArrayList<>();
            }
            currentObject = object;
            current.add("new Source<>(" + JavaLiterals.quote(String.join(".", source.path().segments()))
                    + ", " + converter + ")");
        }
        if (!current.isEmpty()) {
            groups.add("runtime.value(" + currentObject + ", List.of(" + String.join(", ", current) + "))");
        }
        String lookup = groups.getLast();
        for (int i = groups.size() - 2; i >= 0; i--) {
            lookup = "runtime.or(" + groups.get(i) + ", " + lookup + ")";
        }
        return lookup;
    }

    /** The converter as function: the method of the catalogue, or applied to every element of a JSON list. */
    private static String converter(final org.hiero.sdk.v3.metalang.tck.Converter converter,
                                    final TckBindings.Collection collection) {
        return switch (collection) {
            case NONE -> "convert::" + converter.id();
            case LIST -> "json -> BindingSupport.list(json, convert::" + converter.id() + ")";
            case SET -> "json -> BindingSupport.set(json, convert::" + converter.id() + ")";
        };
    }

    private static String apply(final String converter, final String argument) {
        return converter.startsWith("convert::") ? "convert." + converter.substring("convert::".length()) + "("
                + argument + ")" : "BindingSupport.apply(" + argument + ", " + converter + ")";
    }

    /**
     * A list built with {@code each}: nested loops over the generators. A generator over objects iterates the JSON
     * list named by the first segment of its path, the rest names the object inside each element
     * ({@code transfers.hbar}; elements without that object are skipped); a generator over values binds every
     * element of a JSON list to a name.
     */
    private static String elements(final FieldDefinition field, final TckBindings.Elements elements,
                                   final String json, final @Nullable String parent, final int depth,
                                   final StringBuilder body, final String indent, final Imports imports,
                                   final JavaContext context) {
        final String list = JavaKeywords.identifier(field.name()) + (depth > 1 ? String.valueOf(depth) : "");
        final String elementType = imports.use(JavaNames.packageName(elements.elementType().name().namespace()),
                elements.elementType().name().name());
        imports.use("java.util", "List");
        imports.use("java.util", "ArrayList");
        body.append(indent).append("final List<").append(elementType).append("> ").append(list)
                .append(" = new ArrayList<>();\n");
        String scope = json;
        String enclosing = parent;
        String inner = indent;
        final boolean single = elements.generators().size() == 1;
        for (int i = 0; i < elements.generators().size(); i++) {
            final Binding.Generator generator = elements.generators().get(i);
            final String suffix = depth + (single ? "" : "_" + (i + 1));
            final String owner = generator.path().parent() ? Objects.requireNonNull(enclosing,
                    "'^' outside of 'each'") : scope;
            if (generator.name() == null) {
                final String element = "element" + suffix;
                final String item = "item" + suffix;
                body.append(inner).append("for (final Map<String, Object> ").append(element)
                        .append(" : runtime.objects(").append(owner).append(", ")
                        .append(JavaLiterals.quote(generator.path().first())).append(")) {\n");
                inner += INDENT;
                if (generator.path().segments().size() == 1) {
                    body.append(inner).append("final Map<String, Object> ").append(item).append(" = ")
                            .append(element).append(";\n");
                } else {
                    body.append(inner).append("final Map<String, Object> ").append(item).append(" = runtime.object(")
                            .append(element).append(", ").append(JavaLiterals.quote(generator.path().rest().toString()))
                            .append(");\n")
                            .append(inner).append("if (").append(item).append(" == null) {\n")
                            .append(inner).append(INDENT).append("continue;\n")
                            .append(inner).append("}\n");
                }
                scope = item;
                enclosing = element;
            } else {
                final String value = "value" + suffix;
                final String next = "scope" + suffix;
                body.append(inner).append("for (final Object ").append(value).append(" : BindingSupport.elements(")
                        .append("runtime.value(").append(owner).append(", List.of(new Source<>(")
                        .append(JavaLiterals.quote(String.join(".", generator.path().segments())))
                        .append(", json -> json))), ").append(generator.optional()).append(")) {\n");
                inner += INDENT;
                body.append(inner).append("final Map<String, Object> ").append(next).append(" = BindingSupport.with(")
                        .append(scope).append(", ").append(JavaLiterals.quote(generator.name())).append(", ")
                        .append(value).append(");\n");
                scope = next;
            }
        }
        rejectUnsupported(elements.members(), scope, body, inner);
        final String construction = construct(elements.elementType(), elements.members(), scope, enclosing,
                depth + 1, body, inner, imports, context);
        body.append(inner).append(list).append(".add(").append(construction).append(");\n");
        for (int i = elements.generators().size() - 1; i >= 0; i--) {
            body.append(indent).append(INDENT.repeat(i)).append("}\n");
        }
        return list;
    }

    /**
     * A nested object: the variant selected by the presence of its parameter, created from the current JSON object or
     * from the object at the path.
     */
    private static String nested(final FieldDefinition field, final TckBindings.Nested nested, final String json,
                                 final @Nullable String parent, final int depth, final StringBuilder body,
                                 final String indent, final Imports imports, final JavaContext context) {
        String scope = json;
        String enclosing = parent;
        if (nested.path() != null) {
            scope = JavaKeywords.identifier(field.name()) + "Json" + depth;
            body.append(indent).append("final Map<String, Object> ").append(scope).append(" = runtime.object(")
                    .append(nested.path().parent() ? Objects.requireNonNull(parent, "'^' outside of 'each'") : json)
                    .append(", ").append(JavaLiterals.quote(String.join(".", nested.path().segments())))
                    .append(");\n");
            enclosing = json;
        }
        String expression = "null";
        for (int i = nested.variants().size() - 1; i >= 0; i--) {
            final TckBindings.Variant variant = nested.variants().get(i);
            final String construction = construct(variant.type(), variant.members(), scope, enclosing, depth + 1,
                    body, indent, imports, context);
            expression = variant.when() == null ? construction
                    : "(" + present(variant.when().parent() ? Objects.requireNonNull(enclosing) : scope,
                    new Binding.Path(false, variant.when().segments()), imports) + " ? " + construction + " : "
                    + expression + ")";
        }
        if (nested.path() != null) {
            expression = scope + " == null ? null : " + expression;
        }
        return wrap(field, expression, nested.path() != null ? nested.path().toString()
                : nested.variants().stream().filter(v -> v.when() != null).map(v -> v.when().toString()).collect(Collectors.joining(" | ")),
                imports, context);
    }

    /** The access to a result value: accessors, null-safe after a nullable attribute. */
    private static String access(final String root, final List<FieldDefinition> fields, final Imports imports) {
        final StringBuilder java = new StringBuilder(root);
        boolean optional = false;
        for (int i = 0; i < fields.size(); i++) {
            final String accessor = JavaMembers.accessor(fields.get(i).name(), false) + "()";
            if (optional) {
                java.append(".map(v -> v.").append(accessor).append(')');
            } else {
                java.append('.').append(accessor);
            }
            if (!optional && i < fields.size() - 1 && fields.get(i).hasAnnotation("nullable")) {
                java.insert(0, imports.use("java.util", "Optional") + ".ofNullable(").append(')');
                optional = true;
            }
        }
        return optional ? java + ".orElse(null)" : java.toString();
    }

    // --- common transaction parameters ---------------------------------------------------------------

    private static GeneratedFile commonClass(final Optional<TckBindings.Resolved> common, final JavaContext context) {
        final Imports imports = context.imports(PACKAGE, "CommonBindings");
        imports.use("java.util", "Map");
        imports.use("org.jspecify.annotations", "Nullable");
        final String transaction = imports.use(JavaNames.packageName("consensusnode.transactions"),
                "Transaction");
        final String indent = INDENT + INDENT;
        final StringBuilder body = new StringBuilder();
        if (common.isPresent()) {
            documentationOf(common.get(), body);
            rejectUnsupported(common.get().members(), "params", body, indent);
            for (final TckBindings.Member member : common.get().members()) {
                if (member instanceof TckBindings.Value value) {
                    final String name = JavaKeywords.identifier(value.field().name());
                    body.append(indent).append("final var ").append(name).append(" = ")
                            .append(lookup(value, "params", null, imports)).append(";\n")
                            .append(indent).append("if (").append(name).append(" != null) {\n")
                            .append(indent).append(INDENT).append("transaction.")
                            .append(InterfaceGenerator.setter(value.field().name())).append('(').append(name)
                            .append(");\n")
                            .append(indent).append("}\n");
                }
            }
        }
        final String members = fields("CommonBindings", false)
                + INDENT + "/// Applies the common transaction parameters to a transaction.\n"
                + INDENT + "///\n"
                + INDENT + "/// @param transaction the transaction\n"
                + INDENT + "/// @param params      the parameters, `null` if none are sent\n"
                + INDENT + "void apply(final " + transaction
                + "<?, ?> transaction, final @Nullable Map<String, Object> params) {\n"
                + indent + "if (params == null) {\n"
                + indent + INDENT + "return;\n"
                + indent + "}\n"
                + body
                + INDENT + "}\n";
        contractImports(members, imports);
        final String java = JavaGenerator.HEADER + '\n'
                + "package " + PACKAGE + ";\n\n"
                + imports.render() + '\n'
                + "/// The common transaction parameters (`" + TckSpecifications.COMMON + "`) of all transactions.\n"
                + "final class CommonBindings {\n\n"
                + members
                + "}\n";
        return new GeneratedFile(SOURCE_ROOT + "CommonBindings.java", JavaGenerator.annotated(java));
    }

    private static void documentationOf(final TckBindings.Resolved common, final StringBuilder body) {
        for (final String line : common.binding().documentation().lines().toList()) {
            body.append(INDENT).append(INDENT).append("// ").append(line).append('\n');
        }
    }

    private static void documentation(final String documentation, final StringBuilder java) {
        for (final String line : documentation.lines().toList()) {
            java.append(INDENT).append("/// ").append(line).append('\n');
        }
    }

    /** Imports the contract classes that the generated code uses; a name clash cannot be generated. */
    private static void contractImports(final String code, final Imports imports) {
        for (final String name : CONTRACT_CLASSES) {
            if (code.matches("(?s).*\\b" + name + "\\b.*")
                    && !imports.use(JavaTckContractGenerator.PACKAGE, name).equals(name)) {
                throw new IllegalStateException("The contract class " + name + " clashes with a type of the API");
            }
        }
    }

    /** The registry of the transaction builders, for transactions that are part of another request. */
    private static GeneratedFile requestsClass(final JavaContext context) {
        final Imports imports = context.imports(PACKAGE, "Requests");
        imports.use("java.util", "HashMap");
        imports.use("java.util", "Map");
        imports.use("java.util.function", "Function");
        imports.use("org.jspecify.annotations", "Nullable");
        final String transaction = imports.use(JavaNames.packageName("consensusnode.transactions"), "Transaction");
        final String members = """
                    private final TckRuntime runtime;
                    private final Map<String, Function<Map<String, Object>, $T<?, ?>>> builders = new HashMap<>();

                    /// Creates the registry.
                    ///
                    /// @param runtime the runtime
                    Requests(final TckRuntime runtime) {
                        this.runtime = runtime;
                    }

                    /// Registers the builder of the transaction of a method.
                    ///
                    /// @param method  the method
                    /// @param builder the builder: JSON parameters to the transaction
                    void put(final String method, final Function<Map<String, Object>, $T<?, ?>> builder) {
                        builders.put(method, builder);
                    }

                    /// Builds the transaction of a nested request (`method` and `params`) without sending it.
                    ///
                    /// @param request the request, `null` if absent
                    /// @return the transaction, `null` if the request is absent
                    /// @throws IllegalArgumentException if the method has no transaction binding
                    @Nullable $T<?, ?> build(final @Nullable Map<String, Object> request) {
                        if (request == null) {
                            return null;
                        }
                        final Object method = request.get("method");
                        final Function<Map<String, Object>, $T<?, ?>> builder = builders.get(String.valueOf(method));
                        if (builder == null) {
                            throw new IllegalArgumentException("not a transaction method of the bindings: " + method);
                        }
                        final Map<String, Object> params = runtime.object(request, "params");
                        return builder.apply(params == null ? Map.of() : params);
                    }
                """.replace("$T", transaction);
        contractImports(members, imports);
        final String java = JavaGenerator.HEADER + '\n'
                + "package " + PACKAGE + ";\n\n"
                + imports.render() + '\n'
                + "/// The builders of the transactions of all bindings, for a transaction that is part of another request\n"
                + "/// (`request` in the bindings, e.g. the scheduled transaction of a schedule).\n"
                + "final class Requests {\n\n"
                + members
                + "}\n";
        return new GeneratedFile(SOURCE_ROOT + "Requests.java", JavaGenerator.annotated(java));
    }

    /** The helpers of the generated bindings; they depend on nothing but the JDK. */
    private static final String BINDING_SUPPORT = """
            import java.util.ArrayList;
            import java.util.Collection;
            import java.util.Collections;
            import java.util.LinkedHashMap;
            import java.util.LinkedHashSet;
            import java.util.List;
            import java.util.Map;
            import java.util.Set;
            import java.util.function.Function;
            import org.jspecify.annotations.Nullable;

            /// Helpers of the generated bindings: lists of values and the names bound by `each name in list`.
            final class BindingSupport {

                private BindingSupport() {
                }

                /// Splits bytes into chunks of at most `size` bytes, for the transactions of a `chunk` binding. Empty bytes
                /// are one empty chunk, so that one transaction is still sent; absent bytes are one `null` chunk, with
                /// which the builder reads the value as without `chunk` (its default, or the error that it is missing).
                ///
                /// @param value the bytes, `null` if the JSON parameter is absent
                /// @param size  the size of a chunk
                /// @param max   the maximum number of chunks
                /// @return the chunks
                /// @throws IllegalArgumentException if the size or the maximum is below 1, or more chunks are needed
                static List<byte @Nullable []> chunks(final byte @Nullable [] value, final @Nullable Integer size,
                                                      final @Nullable Integer max) {
                    if (size == null || size < 1) {
                        throw new IllegalArgumentException("the size of a chunk must be at least 1, but is " + size);
                    }
                    if (max == null || max < 1) {
                        throw new IllegalArgumentException("the maximum number of chunks must be at least 1, but is " + max);
                    }
                    if (value == null) {
                        return Collections.singletonList(null);
                    }
                    final List<byte[]> chunks = new ArrayList<>();
                    for (int start = 0; start < value.length || chunks.isEmpty(); start += size) {
                        chunks.add(java.util.Arrays.copyOfRange(value, start, Math.min(value.length, start + size)));
                    }
                    if (chunks.size() > max) {
                        throw new IllegalArgumentException("the contents need " + chunks.size()
                                + " chunks of " + size + " bytes, but at most " + max + " are allowed");
                    }
                    return chunks;
                }

                /// Converts every element of a JSON list.
                ///
                /// @param json      the JSON list
                /// @param converter the converter of an element
                /// @param <T>       the element type
                /// @return the values
                /// @throws IllegalArgumentException if the JSON value is no list
                static <T> List<T> list(final Object json, final Function<Object, T> converter) {
                    final List<T> values = new ArrayList<>();
                    for (final Object element : elements(json, false)) {
                        values.add(converter.apply(element));
                    }
                    return Collections.unmodifiableList(values);
                }

                /// Converts every element of a JSON list, or a single JSON value as list of one element (the conditions
                /// of a repeated query parameter).
                ///
                /// @param json      the JSON list or value
                /// @param converter the converter of an element
                /// @param <T>       the element type
                /// @return the values
                static <T> List<T> values(final Object json, final Function<Object, T> converter) {
                    return json instanceof List<?> ? list(json, converter) : List.of(converter.apply(json));
                }

                /// Converts every element of a JSON list into a set (in the order of the list).
                ///
                /// @param json      the JSON list
                /// @param converter the converter of an element
                /// @param <T>       the element type
                /// @return the values
                /// @throws IllegalArgumentException if the JSON value is no list
                static <T> Set<T> set(final Object json, final Function<Object, T> converter) {
                    return Collections.unmodifiableSet(new LinkedHashSet<>(list(json, converter)));
                }

                /// Converts every value into JSON.
                ///
                /// @param values    the values
                /// @param converter the converter of a value
                /// @param <T>       the value type
                /// @return the JSON list
                static <T> List<Object> json(final Collection<? extends T> values,
                                             final Function<? super T, Object> converter) {
                    final List<Object> json = new ArrayList<>();
                    for (final T value : values) {
                        json.add(converter.apply(value));
                    }
                    return json;
                }

                /// Applies a converter to a constant.
                ///
                /// @param json      the constant
                /// @param converter the converter
                /// @param <T>       the type
                /// @return the value
                static <T> T apply(final Object json, final Function<Object, T> converter) {
                    return converter.apply(json);
                }

                /// Returns the elements of a JSON list.
                ///
                /// @param json     the JSON list, `null` if absent
                /// @param optional whether an absent list counts as one element `null`
                /// @return the elements
                /// @throws IllegalArgumentException if the JSON value is no list
                static List<?> elements(final @Nullable Object json, final boolean optional) {
                    if (json == null) {
                        return optional ? Collections.singletonList(null) : List.of();
                    }
                    if (!(json instanceof List<?> list)) {
                        throw new IllegalArgumentException("not a JSON list: " + json);
                    }
                    return list;
                }

                /// Returns a JSON object with a name bound to a value (absent if the value is `null`).
                ///
                /// @param json  the JSON object
                /// @param name  the name
                /// @param value the value
                /// @return the JSON object with the name
                static Map<String, Object> with(final Map<String, Object> json, final String name,
                                                final @Nullable Object value) {
                    final Map<String, Object> result = new LinkedHashMap<>(json);
                    if (value == null) {
                        result.remove(name);
                    } else {
                        result.put(name, value);
                    }
                    return result;
                }
            }
            """;

    // --- main class and build ------------------------------------------------------------------------

    private static GeneratedFile mainClass(final List<String> classes) {
        final StringBuilder java = new StringBuilder(JavaGenerator.HEADER).append('\n')
                .append("package ").append(PACKAGE).append(";\n\n")
                .append("import java.io.IOException;\n")
                .append("import java.util.LinkedHashMap;\n")
                .append("import java.util.Map;\n")
                .append("import java.util.ServiceLoader;\n")
                .append("import ").append(JavaTckContractGenerator.PACKAGE).append(".Handler;\n")
                .append("import ").append(JavaTckContractGenerator.PACKAGE).append(".TckRuntime;\n")
                .append("import ").append(JavaTckContractGenerator.PACKAGE).append(".TckServer;\n\n")
                .append("/// Starts the TCK server: `java -jar hiero-sdk-tck.jar [port]` (default 8544).\n")
                .append("public final class TckMain {\n\n")
                .append(INDENT).append("private TckMain() {\n")
                .append(INDENT).append("}\n\n")
                .append(INDENT).append("/// Creates the server with all methods and the runtime on the class path.\n")
                .append(INDENT).append("///\n")
                .append(INDENT).append("/// @return the server, not started\n")
                .append(INDENT).append("/// @throws IllegalStateException if there is no runtime on the class path\n")
                .append(INDENT).append("public static TckServer server() {\n")
                .append(INDENT).append(INDENT).append("final TckRuntime runtime = ServiceLoader.load(TckRuntime.class, ")
                .append("TckMain.class.getClassLoader())\n")
                .append(INDENT).append(INDENT).append(INDENT).append(INDENT)
                .append(".findFirst().orElseThrow(() -> new IllegalStateException(\"No \" + ")
                .append("TckRuntime.class.getName()\n")
                .append(INDENT).append(INDENT).append(INDENT).append(INDENT).append(INDENT).append(INDENT)
                .append("+ \" on the class path\"));\n")
                .append(INDENT).append(INDENT).append("final CommonBindings common = new CommonBindings(runtime);\n")
                .append(INDENT).append(INDENT).append("final Requests requests = new Requests(runtime);\n")
                .append(INDENT).append(INDENT)
                .append("final Map<String, Handler> methods = new LinkedHashMap<>();\n");
        classes.forEach(c -> java.append(INDENT).append(INDENT).append("new ").append(c)
                .append("(runtime, common, requests).register(methods);\n"));
        java.append(INDENT).append(INDENT).append("return runtime.server(methods);\n")
                .append(INDENT).append("}\n\n")
                .append(INDENT).append("/// Starts the server.\n")
                .append(INDENT).append("///\n")
                .append(INDENT).append("/// @param args the port (optional)\n")
                .append(INDENT).append("/// @throws IOException if the server cannot be started\n")
                .append(INDENT).append("public static void main(final String[] args) throws IOException {\n")
                .append(INDENT).append(INDENT).append("final int port = server().start(args.length > 0 ")
                .append("? Integer.parseInt(args[0]) : 8544);\n")
                .append(INDENT).append(INDENT)
                .append("System.out.println(\"TCK server listening on port \" + port);\n")
                .append(INDENT).append("}\n")
                .append("}\n");
        return new GeneratedFile(SOURCE_ROOT + "TckMain.java", JavaGenerator.annotated(java.toString()));
    }

    /**
     * Creates the pom of a project that depends on the generated API.
     *
     * @param directory   the directory of the project
     * @param artifactId  the artifact
     * @param name        the display name
     * @param description the description
     * @param artifactIds the artifacts of the generated API
     * @param more        further artifacts of the same group
     * @param config      the configuration of the generated API
     * @param server      whether the project is the executable server (runtime dependency, manifest, libraries)
     * @return the pom
     */
    static GeneratedFile pom(final String directory, final String artifactId, final String name,
                             final String description, final List<String> artifactIds, final List<String> more,
                             final JavaGeneratorConfig config, final boolean server) {
        final StringBuilder xml = new StringBuilder("<!-- ").append(JavaGenerator.MARKER).append(" -->\n")
                .append("<project xmlns=\"http://maven.apache.org/POM/4.0.0\"\n")
                .append("         xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"\n")
                .append("         xsi:schemaLocation=\"http://maven.apache.org/POM/4.0.0 ")
                .append("https://maven.apache.org/xsd/maven-4.0.0.xsd\">\n")
                .append("    <modelVersion>4.0.0</modelVersion>\n\n")
                .append("    <groupId>").append(config.groupId()).append("</groupId>\n")
                .append("    <artifactId>").append(artifactId).append("</artifactId>\n")
                .append("    <version>").append(config.version()).append("</version>\n\n")
                .append("    <name>").append(name).append("</name>\n")
                .append("    <description>").append(description).append("</description>\n\n")
                .append("    <properties>\n")
                .append("        <maven.compiler.release>25</maven.compiler.release>\n")
                .append("        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>\n")
                .append("    </properties>\n\n")
                .append("    <dependencies>\n");
        for (final String dependency : java.util.stream.Stream.concat(more.stream(), artifactIds.stream()).toList()) {
            xml.append(dependency(config.groupId(), dependency, "${project.version}", null));
        }
        xml.append(dependency("org.jspecify", "jspecify", MavenGenerator.JSPECIFY_VERSION, null));
        if (server) {
            xml.append("        <!-- the implementation of the contract, found with the ServiceLoader: the server is ")
                    .append("compiled\n             without it -->\n")
                    .append(dependency(config.groupId(), RUNTIME_ARTIFACT, "${project.version}", "runtime"));
        }
        xml.append("    </dependencies>\n\n")
                .append("    <build>\n")
                .append("        <plugins>\n")
                .append("            <plugin>\n")
                .append("                <groupId>org.apache.maven.plugins</groupId>\n")
                .append("                <artifactId>maven-compiler-plugin</artifactId>\n")
                .append("                <version>3.14.0</version>\n")
                .append("                <configuration>\n")
                .append("                    <compilerArgs>\n")
                .append("                        <arg>-Xlint:all</arg>\n")
                .append("                        <arg>-Werror</arg>\n")
                .append("                    </compilerArgs>\n")
                .append("                </configuration>\n")
                .append("            </plugin>\n");
        if (server) {
            xml.append("            <plugin>\n")
                    .append("                <groupId>org.apache.maven.plugins</groupId>\n")
                    .append("                <artifactId>maven-jar-plugin</artifactId>\n")
                    .append("                <version>3.4.2</version>\n")
                    .append("                <configuration>\n")
                    // the manifest lists the dependencies: rewritten also when no class changed, in an incremental
                    // build (the profile tck of sdk-java/impl builds the server in its reactor)
                    .append("                    <forceCreation>true</forceCreation>\n")
                    .append("                    <archive>\n")
                    .append("                        <manifest>\n")
                    .append("                            <mainClass>").append(PACKAGE).append(".TckMain</mainClass>\n")
                    .append("                            <addClasspath>true</addClasspath>\n")
                    .append("                            <classpathPrefix>lib/</classpathPrefix>\n")
                    .append("                        </manifest>\n")
                    .append("                    </archive>\n")
                    .append("                </configuration>\n")
                    .append("            </plugin>\n")
                    .append("            <!-- the dependencies next to the jar, so that java -jar finds them -->\n")
                    .append("            <plugin>\n")
                    .append("                <groupId>org.apache.maven.plugins</groupId>\n")
                    .append("                <artifactId>maven-dependency-plugin</artifactId>\n")
                    .append("                <version>3.8.1</version>\n")
                    .append("                <executions>\n")
                    .append("                    <execution>\n")
                    .append("                        <phase>package</phase>\n")
                    .append("                        <goals>\n")
                    .append("                            <goal>copy-dependencies</goal>\n")
                    .append("                        </goals>\n")
                    .append("                        <configuration>\n")
                    .append("                            <includeScope>runtime</includeScope>\n")
                    .append("                            <outputDirectory>${project.build.directory}/lib")
                    .append("</outputDirectory>\n")
                    .append("                        </configuration>\n")
                    .append("                    </execution>\n")
                    .append("                </executions>\n")
                    .append("            </plugin>\n");
        }
        xml.append("        </plugins>\n")
                .append("    </build>\n")
                .append("</project>\n");
        return new GeneratedFile(directory + "/pom.xml", xml.toString());
    }

    private static String dependency(final String groupId, final String artifactId, final String version,
                                     final @Nullable String scope) {
        return "        <dependency>\n"
                + "            <groupId>" + groupId + "</groupId>\n"
                + "            <artifactId>" + artifactId + "</artifactId>\n"
                + "            <version>" + version + "</version>\n"
                + (scope == null ? "" : "            <scope>" + scope + "</scope>\n")
                + "        </dependency>\n";
    }
}
