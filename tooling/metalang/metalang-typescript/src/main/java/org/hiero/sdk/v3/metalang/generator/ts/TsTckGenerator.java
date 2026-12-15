package org.hiero.sdk.v3.metalang.generator.ts;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.hiero.sdk.v3.metalang.generator.GeneratedFile;
import org.hiero.sdk.v3.metalang.generator.GenerationException;
import org.hiero.sdk.v3.metalang.model.FieldDefinition;
import org.hiero.sdk.v3.metalang.model.LinkedModel;
import org.hiero.sdk.v3.metalang.model.ParameterDefinition;
import org.hiero.sdk.v3.metalang.model.QualifiedName;
import org.hiero.sdk.v3.metalang.model.Type;
import org.hiero.sdk.v3.metalang.model.TypeDefinition;
import org.hiero.sdk.v3.metalang.semantic.BuiltinType;
import org.hiero.sdk.v3.metalang.tck.Binding;
import org.hiero.sdk.v3.metalang.tck.Converter;
import org.hiero.sdk.v3.metalang.tck.TckBindings;
import org.hiero.sdk.v3.metalang.tck.TckSpecifications;
import org.jspecify.annotations.Nullable;

/**
 * Generates the TypeScript TCK server (see {@code docs/runbooks/tck-binding.md} and ADR-0007) as two npm packages:
 * <ul>
 *   <li>{@code contract} ({@code <scope>/tck-contract}): the contract with the hand-written runtime — interfaces and
 *       types only. {@code Converters} is derived from the converter catalogue;</li>
 *   <li>{@code server} ({@code <scope>/tck-server}): one class per bindings file whose methods build the request
 *       from the JSON parameters, execute it and convert the receipt or response into the JSON result. It is compiled
 *       against the generated API and the contract only; the runtime ({@code tck/runtime/ts}, package
 *       {@code <scope>/tck-runtime}) implements the contract and is loaded with a dynamic {@code import} at
 *       start.</li>
 * </ul>
 * The packages are members of the npm workspace of the repository root, which links them with the generated API,
 * the support package and the runtime.
 */
public final class TsTckGenerator {

    /** The directory of the contract package in the output. */
    static final String CONTRACT = "contract";

    /** The directory of the server package in the output. */
    static final String SERVER = "server";

    private static final String INDENT = "    ";
    private static final Pattern PACKAGE_IMPORT = Pattern.compile("from \"(@[^/\"]+/[^/\"]+)");

    private final TsGeneratorConfig config;
    private final String api;

    /**
     * Creates a generator.
     *
     * @param config the configuration of the generated API (scope, version, support package)
     * @param api    the directory of the generated API workspace, relative to the output directory (e.g.
     *               {@code ../ts})
     */
    public TsTckGenerator(final TsGeneratorConfig config, final String api) {
        this.config = Objects.requireNonNull(config, "config must not be null");
        this.api = Objects.requireNonNull(api, "api must not be null").replace('\\', '/');
    }

    /**
     * Generates the contract and the TCK server.
     *
     * @param model    the linked model of the specs
     * @param bindings the resolved bindings (must be free of errors)
     * @return the generated files, sorted by path ({@code contract/...} and {@code server/...})
     * @throws GenerationException if a bound type is not part of the generated API
     */
    public List<GeneratedFile> generate(final LinkedModel model, final TckBindings.Bindings bindings) {
        Objects.requireNonNull(model, "model must not be null");
        Objects.requireNonNull(bindings, "bindings must not be null");
        if (bindings.hasErrors()) {
            throw new GenerationException(bindings.diagnostics().stream().map(Object::toString).toList());
        }
        final TsContext context = new TsContext(config, model);
        final List<String> problems = new ArrayList<>();
        final List<GeneratedFile> files = new ArrayList<>();
        try {
            files.addAll(contract(context));
        } catch (final IllegalStateException | NullPointerException e) {
            problems.add("contract: " + e.getMessage());
        }
        final List<String> classes = new ArrayList<>();
        final List<GeneratedFile> server = new ArrayList<>();
        bindings.bindings().stream().collect(Collectors.groupingBy(TckBindings.Resolved::file,
                java.util.TreeMap::new, Collectors.toList())).forEach((file, resolved) -> {
                    final String className = className(file);
                    classes.add(className);
                    try {
                        server.add(bindingsClass(className, file, resolved, context));
                    } catch (final IllegalStateException | NullPointerException e) {
                        problems.add(file + ": " + e.getMessage());
                    }
                });
        try {
            server.add(commonClass(bindings.common(), context));
        } catch (final IllegalStateException | NullPointerException e) {
            problems.add("common transaction parameters: " + e.getMessage());
        }
        if (!problems.isEmpty()) {
            throw new GenerationException(problems);
        }
        server.add(new GeneratedFile(SERVER + "/src/BindingSupport.ts", TsGenerator.HEADER + "\n"
                + BINDING_SUPPORT.replace("@hiero/tck-contract", contractPackage())));
        server.add(requestsModule(context));
        server.add(serverModule(classes));
        server.add(new GeneratedFile(SERVER + "/src/main.ts", TsGenerator.HEADER + """

                import { createServer } from "./server.js";

                // Starts the TCK server: `node dist/main.js [port]` (default 8544).
                const server = await createServer();
                const port = await server.start(process.argv[2] === undefined ? 8544 : Number(process.argv[2]));
                console.log(`TCK server listening on port ${port}`);
                """));
        server.add(new GeneratedFile(SERVER + "/src/index.ts", TsGenerator.HEADER + "\n"
                + "export { createServer } from \"./server.js\";\n"));
        files.addAll(server);
        files.add(packageJson(SERVER, "tck-server", "The JSON-RPC server of the Hiero SDK TCK for the TypeScript API.",
                server, List.of(contractPackage(), runtimePackage()), "server.js"));
        files.add(tsconfig(SERVER, server, List.of("../" + CONTRACT)));
        return files.stream().sorted().toList();
    }

    /**
     * Returns the class of a bindings file: {@code crypto-service.md} becomes {@code CryptoServiceBindings}.
     *
     * @param file the bindings file
     * @return the class name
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

    private String contractPackage() {
        return config.scope() + "/tck-contract";
    }

    private String runtimePackage() {
        return config.scope() + "/tck-runtime";
    }

    // --- contract ------------------------------------------------------------------------------------

    private List<GeneratedFile> contract(final TsContext context) {
        final List<GeneratedFile> files = new ArrayList<>();
        files.add(converters(context));
        final TsImports imports = new TsImports(context, "", CONTRACT + "/src");
        final String transaction = imports.type(new QualifiedName("consensusnode.transactions", "Transaction"));
        final String receipt = imports.type(new QualifiedName("consensusnode.transactions", "Receipt"));
        final String query = imports.type(new QualifiedName("consensusnode.queries", "Query"));
        final String queryResponse = imports.type(new QualifiedName("consensusnode.queries", "QueryResponse"));
        String body = RUNTIME.replace("$Transaction", transaction).replace("$Receipt", receipt)
                .replace("$QueryResponse", queryResponse).replace("$Query", query);
        if (context.isGenerated(MIRROR_NODE_CLIENT) && context.isGenerated(PAGE)) {
            body = body.replace(SERVER_METHOD, MIRROR_METHODS.replace("$MirrorNodeClient",
                    imports.type(MIRROR_NODE_CLIENT)).replace("$Page", imports.type(PAGE)) + SERVER_METHOD);
        }
        files.add(new GeneratedFile(CONTRACT + "/src/TckRuntime.ts", TsGenerator.HEADER + "\n"
                + "import type { Converters } from \"./Converters.js\";\n" + imports.render() + "\n" + body));
        files.add(new GeneratedFile(CONTRACT + "/src/index.ts", TsGenerator.HEADER + "\n"
                + "/**\n * The contract between the generated TCK server and the hand-written TCK runtime.\n *\n"
                + " * @packageDocumentation\n */\n"
                + "export * from \"./Converters.js\";\nexport * from \"./TckRuntime.js\";\n"));
        files.add(packageJson(CONTRACT, "tck-contract",
                "The contract between the generated TCK server and the hand-written TCK runtime.", files, List.of(),
                "index.js"));
        files.add(tsconfig(CONTRACT, files, List.of()));
        return files;
    }

    /** The interface of the converter catalogue. */
    private GeneratedFile converters(final TsContext context) {
        final TsImports imports = new TsImports(context, "", CONTRACT + "/src");
        final StringBuilder methods = new StringBuilder();
        for (final Converter converter : Converter.values()) {
            if (converter.type() instanceof Type.DeclaredType declared && !context.isGenerated(declared.name())) {
                continue; // no binding can use it: its type is not part of the API
            }
            final String type = tsType(converter, context, imports);
            if (converter.inbound()) {
                methods.append('\n').append(TsDoc.render(INDENT, List.of("`" + converter.id() + "`: "
                                + converter.description() + " JSON to value."),
                        List.of("@param json - the JSON value (string, number or boolean)", "@returns the value"),
                        false))
                        .append(INDENT).append(converter.id()).append("(json: unknown): ").append(type).append(";\n");
            }
            if (converter.outbound()) {
                methods.append('\n').append(TsDoc.render(INDENT, List.of("`" + converter.id() + "`: "
                                + converter.description() + " Value to JSON."),
                        List.of("@param value - the value", "@returns the JSON value"), false))
                        .append(INDENT).append(converter.id()).append("Json(value: ").append(type)
                        .append("): unknown;\n");
            }
        }
        final String code = "/**\n"
                + " * The converter catalogue of the TCK bindings: conversions between the JSON conventions of the TCK\n"
                + " * and API values. Every language implements it once in its runtime; the generated server only\n"
                + " * calls it.\n"
                + " */\n"
                + "export interface Converters {\n" + methods + "}\n";
        final String rendered = imports.render(code);
        return new GeneratedFile(CONTRACT + "/src/Converters.ts", TsGenerator.HEADER + "\n"
                + (rendered.isEmpty() ? "" : rendered + "\n") + code);
    }

    /** The TypeScript type of the canonical type of a converter; a generic declared type gets wildcards. */
    private static String tsType(final Converter converter, final TsContext context, final TsImports imports) {
        final Type type = converter.type();
        if (type instanceof Type.DeclaredType declared) {
            final int parameters = context.model().definition(declared).typeParameters().size();
            return TsTypes.type(new Type.DeclaredType(declared.name(),
                    Collections.nCopies(parameters, new Type.WildcardType(null))), imports);
        }
        return TsTypes.type(type, imports);
    }

    /** The Mirror Node client, whose repositories the bindings can call. */
    private static final QualifiedName MIRROR_NODE_CLIENT = new QualifiedName("mirrornode", "MirrorNodeClient");

    /** The page of a paginated result. */
    private static final QualifiedName PAGE = new QualifiedName("common", "Page");

    /** The start of the documentation of {@code server} in {@link #RUNTIME}. */
    private static final String SERVER_METHOD = "    /**\n     * Creates the JSON-RPC server";

    /** The methods of the runtime for the calls of the Mirror Node client. */
    private static final String MIRROR_METHODS = """
                /** The Mirror Node client of a session, on the Mirror Node of its network. */
                mirrorNode(session: Session): $MirrorNodeClient;
                /**
                 * Returns the items of a paginated result: the pages are read one after the other until there are
                 * `take` items or no further page (`null`: all); a negative `take` is rejected.
                 */
                items<T>(first: Promise<$Page<T>>, take: number | null): Promise<T[]>;
            """;

    private static final String RUNTIME = """
            /** A JSON object of a request or result. */
            export type JsonObject = Readonly<Record<string, unknown>>;

            /** A JSON source of a value: a path in a JSON object and the converter of the value. */
            export interface Source<T> {
                /** The path (`memo`, `hbar.amount`). */
                readonly path: string;
                /** The converter of the JSON value. */
                readonly converter: (json: unknown) => T;
            }

            /**
             * The session of a TCK test file (the `sessionId` of its requests). Opaque for the generated server; the
             * runtime keeps the client of the session behind it.
             */
            export interface Session {
                /** The session ID. */
                readonly id: string;
            }

            /** The handler of a JSON-RPC method: returns the result (an object, array or value). */
            export type Handler = (params: JsonObject, session: Session) => Promise<unknown>;

            /** The JSON-RPC server of the TCK. */
            export interface TckServer {
                /** Handles a JSON-RPC request (JSON text) and returns the response (JSON text). */
                handle(request: string): Promise<string>;
                /** Starts the HTTP server on a port (0 for any free port) and returns the port. */
                start(port: number): Promise<number>;
                /** Stops the HTTP server. */
                stop(): Promise<void>;
            }

            /**
             * The runtime of the TCK server: everything the generated server needs besides the API. Every language
             * implements it by hand once; the generated server loads the implementation with a dynamic `import` and is
             * compiled without it.
             */
            export interface TckRuntime {
                /** The converters. */
                readonly converters: Converters;
                /** Returns the converted value of the first source that is present in a JSON object, `null` if none is. */
                value<T>(json: JsonObject, sources: ReadonlyArray<Source<T>>): T | null;
                /** Returns a value the API requires; fails with the TCK parameters it comes from if it is `null`. */
                required<T>(value: T | null, parameters: string): T;
                /** Returns a value, or the default if it is `null`. */
                or<T>(value: T | null, defaultValue: T): T;
                /** Returns a nested JSON object (path `a.b`), `null` if absent. */
                object(json: JsonObject, path: string): JsonObject | null;
                /** Returns the objects of a JSON list, empty if absent. */
                objects(json: JsonObject, path: string): ReadonlyArray<JsonObject>;
                /** Rejects a parameter the API cannot provide, if it is sent. */
                unsupported(json: JsonObject, name: string, reason: string): void;
                /**
                 * Signs a transaction with the operator and the additional signers of the common transaction
                 * parameters, sends it and returns the receipt; a receipt with another status than `SUCCESS` is
                 * answered as error of the network.
                 */
                transaction<R extends $Receipt>(session: Session, transaction: $Transaction<R, any>,
                                                common: JsonObject | null): Promise<R>;
                /** Sends a query and returns the value of its response. */
                query<T>(session: Session, query: $Query<any, $QueryResponse<T>>): Promise<T>;
                /** Adds a field to a JSON result if the value is present; a path (`a.b`) creates nested objects. */
                put<T>(result: Record<string, unknown>, path: string, value: T | null | undefined,
                       converter: (value: T) => unknown): void;
                /**
                 * Creates the JSON-RPC server with the given methods and the runtime methods `setup`, `reset` and
                 * `generateKey`.
                 */
                server(methods: ReadonlyMap<string, Handler>): TckServer;
            }

            /** The module of a runtime: the generated server imports it by its package name. */
            export interface TckRuntimeModule {
                /** Creates the runtime. */
                createRuntime(): TckRuntime;
            }
            """;

    // --- bindings classes ----------------------------------------------------------------------------

    private GeneratedFile bindingsClass(final String className, final String file,
                                        final List<TckBindings.Resolved> bindings, final TsContext context) {
        final TsImports imports = new TsImports(context, "", SERVER + "/src", className);
        final java.util.Map<String, List<TckBindings.Resolved>> methods = new java.util.LinkedHashMap<>();
        bindings.forEach(b -> methods.computeIfAbsent(b.binding().name(), k -> new ArrayList<>()).add(b));
        final List<String> code = new ArrayList<>();
        methods.forEach((name, variants) -> code.addAll(method(name, variants, imports, context)));
        final StringBuilder text = new StringBuilder()
                .append("/** The TCK methods of the bindings file `").append(file).append("`. */\n")
                .append("export class ").append(className).append(" {\n\n");
        final String body = String.join("\n", code);
        final boolean transactions = methods.values().stream()
                .anyMatch(v -> v.getFirst().kind() == TckBindings.Kind.TRANSACTION);
        final boolean requests = body.contains("this.#requests") || transactions;
        text.append(fields(body, true, requests))
                .append(INDENT).append("/** Creates the methods. */\n")
                .append(INDENT).append("constructor(runtime: TckRuntime, common: CommonBindings, requests: Requests) {\n")
                .append(INDENT).append(INDENT).append("this.#runtime = runtime;\n");
        if (body.contains("this.#convert")) {
            text.append(INDENT).append(INDENT).append("this.#convert = runtime.converters;\n");
        }
        if (body.contains("this.#common")) {
            text.append(INDENT).append(INDENT).append("this.#common = common;\n");
        }
        if (requests) {
            text.append(INDENT).append(INDENT).append("this.#requests = requests;\n");
        } else {
            text.append(INDENT).append(INDENT).append("void requests;\n");
        }
        text.append(INDENT).append("}\n\n")
                .append(INDENT).append("/** Registers the methods (and the builders of their transactions). */\n")
                .append(INDENT).append("register(methods: Map<string, Handler>): void {\n");
        methods.forEach((name, variants) -> {
            text.append(INDENT).append(INDENT).append("methods.set(").append(TsLiterals.quote(name))
                    .append(", (params, session) => this.").append(name).append("(params, session));\n");
            if (variants.getFirst().kind() == TckBindings.Kind.TRANSACTION) {
                text.append(INDENT).append(INDENT).append("this.#requests.put(").append(TsLiterals.quote(name))
                        .append(", (params) => this.").append(builder(name, 0)).append("(params));\n");
            }
        });
        text.append(INDENT).append("}\n");
        code.forEach(m -> text.append('\n').append(m));
        text.append("}\n");
        for (final String name : List.of("TckRuntime", "Converters", "Handler", "JsonObject", "Session")) {
            imports.external(contractPackage(), name, false);
        }
        final String rendered = imports.render(text.toString());
        final String support = SUPPORT_FUNCTIONS.stream().filter(f -> Pattern.compile("(?<![.\\w#])" + f + "\\(")
                .matcher(text).find()).collect(Collectors.joining(", "));
        return new GeneratedFile(SERVER + "/src/" + className + ".ts", TsGenerator.HEADER + "\n" + rendered
                + "import type { CommonBindings } from \"./CommonBindings.js\";\n"
                + (support.isEmpty() ? "" : "import { " + support + " } from \"./BindingSupport.js\";\n")
                + "import type { Requests } from \"./Requests.js\";\n\n" + text);
    }

    /** The functions of the generated module {@code BindingSupport}. */
    private static final List<String> SUPPORT_FUNCTIONS = List.of("chunks", "elements", "list", "set", "toJson",
            "values", "withName");

    /** The private fields the methods use. */
    private static String fields(final String body, final boolean common, final boolean requests) {
        final StringBuilder java = new StringBuilder()
                .append(INDENT).append("readonly #runtime: TckRuntime;\n");
        if (body.contains("this.#convert")) {
            java.append(INDENT).append("readonly #convert: Converters;\n");
        }
        if (common && body.contains("this.#common")) {
            java.append(INDENT).append("readonly #common: CommonBindings;\n");
        }
        if (requests) {
            java.append(INDENT).append("readonly #requests: Requests;\n");
        }
        return java.append('\n').toString();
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

    /** The methods of a TCK method: per variant a builder and a handler; with variants the selecting ones. */
    private List<String> method(final String name, final List<TckBindings.Resolved> variants,
                                final TsImports imports, final TsContext context) {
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
                methods.add(call(name, variants.get(i)));
                continue;
            }
            methods.add(handler(name, variant, variants.get(i)));
            methods.add(build(name, variant, variants.get(i), imports, context));
        }
        return methods;
    }

    /**
     * The handler of a call of a method of a repository of the Mirror Node client: the bound parameters (an unbound
     * one is {@code null} or, for a list, empty), the call, and the returned value as result; a page is read up to the
     * limit of {@code take}.
     */
    private String call(final String name, final TckBindings.Resolved binding) {
        final TckBindings.Call call = Objects.requireNonNull(binding.call());
        final String indent = INDENT + INDENT;
        final StringBuilder body = new StringBuilder();
        rejectUnsupported(binding.members(), "params", body, indent);
        final List<String> arguments = new ArrayList<>();
        for (final ParameterDefinition parameter : call.method().parameters()) {
            final Optional<TckBindings.Argument> argument = binding.members().stream()
                    .filter(TckBindings.Argument.class::isInstance).map(TckBindings.Argument.class::cast)
                    .filter(a -> a.parameter().name().equals(parameter.name())).findFirst();
            final boolean collection = parameter.type() instanceof Type.BasicType basic
                    && basic.builtin().category() == BuiltinType.Category.COLLECTION;
            final String empty = parameter.type() instanceof Type.BasicType basic
                    && basic.builtin().name().equals("set") ? "new Set()" : "[]";
            if (argument.isEmpty()) {
                arguments.add(collection ? empty : "null");
                continue;
            }
            final String value = sources(argument.get(), "params");
            if (collection) {
                arguments.add("this.#runtime.or(" + value + ", " + empty + ")");
            } else if (parameter.hasAnnotation("nullable")) {
                arguments.add(value);
            } else {
                arguments.add("this.#runtime.required(" + value + ", " + TsLiterals.quote(parameter.name()) + ")");
            }
        }
        final String invocation = "this.#runtime.mirrorNode(session)." + call.repository().name() + "."
                + call.method().name() + "(" + String.join(", ", arguments) + ")";
        final boolean async = call.method().hasAnnotation("async");
        final String value;
        if (call.paged()) {
            final String take = binding.members().stream().filter(TckBindings.Take.class::isInstance)
                    .map(TckBindings.Take.class::cast).findFirst()
                    .map(t -> "this.#runtime.value(params, [{ path: " + TsLiterals.quote(t.path().toString())
                            + ", converter: (json) => this.#convert.int32(json) }])")
                    .orElse("null");
            value = "await this.#runtime.items(" + (async ? invocation : "Promise.resolve(" + invocation + ")")
                    + ", " + take + ")";
        } else {
            value = async ? "await " + invocation : invocation;
        }
        body.append(indent).append("const response = ").append(value).append(";\n");
        body.append(indent).append("const result: Record<string, unknown> = {};\n");
        results(binding.members(), "response", "result", 1, body, indent);
        body.append(indent).append("return result;\n");
        final StringBuilder code = new StringBuilder();
        if (!binding.binding().documentation().isBlank()) {
            code.append(TsDoc.render(INDENT, List.of(binding.binding().documentation())));
        }
        return code.append(INDENT).append("async ").append(name)
                .append("(params: JsonObject, session: Session): Promise<unknown> {\n")
                .append(body).append(INDENT).append("}\n").toString();
    }

    /** The lookup of the sources of a parameter; a list parameter also accepts a single JSON value. */
    private static String sources(final TckBindings.Argument argument, final String json) {
        final List<String> groups = new ArrayList<>();
        List<String> current = new ArrayList<>();
        for (final TckBindings.Source source : argument.sources()) {
            final String converter = argument.collection() == TckBindings.Collection.NONE
                    ? converter(source.converter(), argument.collection())
                    : "(json) => values(json, (element) => this.#convert." + source.converter().id() + "(element))";
            if (source.path() == null) {
                if (!current.isEmpty()) {
                    groups.add("this.#runtime.value(" + json + ", [" + String.join(", ", current) + "])");
                    current = new ArrayList<>();
                }
                groups.add("(" + converter + ")(" + TsLiterals.quote(Objects.requireNonNull(source.literal())) + ")");
                continue;
            }
            current.add("{ path: " + TsLiterals.quote(String.join(".", source.path().segments()))
                    + ", converter: " + converter + " }");
        }
        if (!current.isEmpty()) {
            groups.add("this.#runtime.value(" + json + ", [" + String.join(", ", current) + "])");
        }
        String lookup = groups.getLast();
        for (int i = groups.size() - 2; i >= 0; i--) {
            lookup = "this.#runtime.or(" + groups.get(i) + ", " + lookup + ")";
        }
        return lookup;
    }

    /**
     * The results: every result is put into the JSON object {@code target}; a list of result objects converts every
     * element into a JSON object with its own results.
     */
    private static void results(final List<TckBindings.Member> members, final String root, final String target,
                                final int depth, final StringBuilder body, final String indent) {
        for (final TckBindings.Member member : members) {
            if (member instanceof TckBindings.Result result) {
                final String converter = "this.#convert." + result.converter().id() + "Json";
                body.append(indent).append("this.#runtime.put(").append(target).append(", ")
                        .append(TsLiterals.quote(result.name().toString())).append(", ")
                        .append(access(root, result.fields()))
                        .append(result.collection() == TckBindings.Collection.NONE
                                ? ", (value) => " + converter + "(value));\n"
                                : ", (values) => toJson(values, (value) => " + converter + "(value)));\n");
            } else if (member instanceof TckBindings.ResultList list) {
                final String element = "element" + depth;
                final String object = "object" + depth;
                body.append(indent).append("this.#runtime.put(").append(target).append(", ")
                        .append(TsLiterals.quote(list.name().toString())).append(", ")
                        .append(access(root, list.fields())).append(", (values").append(depth)
                        .append(") => toJson(values").append(depth).append(", (").append(element).append(") => {\n");
                final String inner = indent + INDENT;
                body.append(inner).append("const ").append(object).append(": Record<string, unknown> = {};\n");
                results(list.members(), element, object, depth + 1, body, inner);
                body.append(inner).append("return ").append(object).append(";\n")
                        .append(indent).append("}));\n");
            } else if (member instanceof TckBindings.Unsupported(final Binding.Unsupported unsupported)
                    && unsupported.result()) {
                body.append(indent).append("// not provided: ").append(unsupported.name()).append(" (")
                        .append(unsupported.reason()).append(")\n");
            }
        }
    }

    private String dispatcher(final String name, final List<TckBindings.Resolved> variants, final boolean build,
                              final TsImports imports) {
        final String indent = INDENT + INDENT;
        final StringBuilder code = new StringBuilder();
        if (build) {
            final String transaction = imports.type(new QualifiedName("consensusnode.transactions", "Transaction"));
            code.append(INDENT).append("/** Builds the transaction of `").append(name).append("` without sending it. */\n")
                    .append(INDENT).append(builder(name, 0)).append("(params: JsonObject): ").append(transaction)
                    .append("<any, any> {\n");
        } else {
            if (!variants.getFirst().binding().documentation().isBlank()) {
                code.append(TsDoc.render(INDENT, List.of(variants.getFirst().binding().documentation())));
            }
            code.append(INDENT).append("async ").append(name)
                    .append("(params: JsonObject, session: Session): Promise<unknown> {\n");
        }
        boolean fallback = false;
        for (int i = 0; i < variants.size(); i++) {
            final Binding.Path when = variants.get(i).binding().when();
            final String call = build ? "this." + builder(name, i + 1) + "(params)"
                    : "this." + name + (i + 1) + "(params, session)";
            if (when == null) {
                code.append(indent).append("return ").append(call).append(";\n");
                fallback = true;
                break;
            }
            code.append(indent).append("if (").append(present("params", when)).append(") {\n")
                    .append(indent).append(INDENT).append("return ").append(call).append(";\n")
                    .append(indent).append("}\n");
        }
        if (!fallback) {
            code.append(indent).append("return this.#runtime.required(null, ").append(TsLiterals.quote(variants
                    .stream().map(v -> String.valueOf(v.binding().when())).collect(Collectors.joining(" | "))))
                    .append(");\n");
        }
        return code.append(INDENT).append("}\n").toString();
    }

    private static String present(final String json, final Binding.Path path) {
        return "this.#runtime.value(" + json + ", [{ path: " + TsLiterals.quote(path.toString())
                + ", converter: (json) => json }]) !== null";
    }

    private String handler(final String name, final int variant, final TckBindings.Resolved binding) {
        final String indent = INDENT + INDENT;
        final StringBuilder body = new StringBuilder();
        final boolean transaction = binding.kind() == TckBindings.Kind.TRANSACTION;
        final String variable = transaction ? "transaction" : "query";
        body.append(indent).append("const ").append(variable).append(" = this.").append(builder(name, variant))
                .append("(params);\n");
        final String value = transaction ? "receipt" : "response";
        final TckBindings.Chunk chunk = chunk(binding);
        if (transaction && chunk != null) {
            // one transaction per chunk, one after the other; the results are those of the last one
            final String builder = builder(name, variant);
            final TckBindings.Value contents = binding.members().stream()
                    .filter(TckBindings.Value.class::isInstance).map(TckBindings.Value.class::cast)
                    .filter(v -> v.field().name().equals(chunk.field().name())).findFirst().orElseThrow();
            body.setLength(0);
            body.append(indent).append("const commonParams = this.#runtime.object(params, ")
                    .append(TsLiterals.quote(TckSpecifications.COMMON)).append(");\n")
                    .append(indent).append("const parts = chunks(").append(lookup(contents, "params", null))
                    .append(", ")
                    .append(lookup(new TckBindings.Value(chunk.field(), chunk.size(), TckBindings.Collection.NONE),
                            "params", null)).append(", ")
                    .append(lookup(new TckBindings.Value(chunk.field(), chunk.max(), TckBindings.Collection.NONE),
                            "params", null)).append(");\n")
                    .append(indent).append("let transaction = this.").append(builder).append("(params, parts[0]);\n")
                    .append(indent).append("this.#common.apply(transaction, commonParams);\n")
                    .append(indent)
                    .append("let receipt = await this.#runtime.transaction(session, transaction, commonParams);\n")
                    .append(indent).append("for (const part of parts.slice(1)) {\n")
                    .append(indent).append(INDENT).append("transaction = this.").append(builder)
                    .append("(params, part);\n")
                    .append(indent).append(INDENT).append("this.#common.apply(transaction, commonParams);\n")
                    .append(indent).append(INDENT)
                    .append("receipt = await this.#runtime.transaction(session, transaction, commonParams);\n")
                    .append(indent).append("}\n");
        } else if (transaction) {
            body.append(indent).append("const commonParams = this.#runtime.object(params, ")
                    .append(TsLiterals.quote(TckSpecifications.COMMON)).append(");\n")
                    .append(indent).append("this.#common.apply(transaction, commonParams);\n")
                    .append(indent)
                    .append("const receipt = await this.#runtime.transaction(session, transaction, commonParams);\n");
        } else {
            body.append(indent).append("const response = await this.#runtime.query(session, query);\n");
        }
        body.append(indent).append("const result: Record<string, unknown> = {};\n");
        results(binding.members(), value, "result", 1, body, indent);
        body.append(indent).append("return result;\n");
        final StringBuilder code = new StringBuilder();
        if (variant == 0) {
            if (!binding.binding().documentation().isBlank()) {
                code.append(TsDoc.render(INDENT, List.of(binding.binding().documentation())));
            }
        } else {
            code.append(INDENT).append("/** Variant ").append(variant).append(" of `").append(name).append("`: `")
                    .append(binding.type().name().name()).append("`. */\n");
        }
        return code.append(INDENT).append("async ").append(name).append(variant > 0 ? String.valueOf(variant) : "")
                .append("(params: JsonObject, session: Session): Promise<unknown> {\n")
                .append(body).append(INDENT).append("}\n").toString();
    }

    private String build(final String name, final int variant, final TckBindings.Resolved binding,
                         final TsImports imports, final TsContext context) {
        final String indent = INDENT + INDENT;
        final StringBuilder body = new StringBuilder();
        rejectUnsupported(binding.members(), "params", body, indent);
        final TckBindings.Chunk chunk = chunk(binding);
        final String request = construct(binding.type(), binding.members(), "params", null, 1, body, indent,
                imports, context, chunk);
        body.append(indent).append("return ").append(request).append(";\n");
        final String type = imports.type(binding.type().name());
        final String documentation = INDENT + "/** Builds the request of `" + name + "`"
                + (variant > 0 ? " (variant " + variant + ")" : "")
                + (chunk == null ? "" : " with `" + chunk.field().name() + "` set to one chunk (`null`: the whole "
                + "value)") + " without sending it. */\n";
        return documentation + INDENT + builder(name, variant) + "(params: JsonObject"
                + (chunk == null ? "" : ", chunk: Uint8Array | null = null") + "): " + type + " {\n" + body
                + INDENT + "}\n";
    }

    /** The JSON parameters the API cannot provide are rejected if they are sent. */
    private static void rejectUnsupported(final List<TckBindings.Member> members, final String json,
                                          final StringBuilder body, final String indent) {
        for (final TckBindings.Member member : members) {
            if (member instanceof TckBindings.Unsupported(final Binding.Unsupported unsupported)
                    && !unsupported.result()) {
                final String call = "this.#runtime.unsupported(" + json + ", " + TsLiterals.quote(unsupported.name())
                        + ", " + TsLiterals.quote(unsupported.reason()) + ");\n";
                if (unsupported.unless() == null) {
                    body.append(indent).append(call);
                } else {
                    // the value the API behaves like is accepted
                    final String accepted = unsupported.unless() instanceof Boolean flag ? flag.toString()
                            : TsLiterals.quote((String) unsupported.unless());
                    body.append(indent).append("if (").append(json).append("[")
                            .append(TsLiterals.quote(unsupported.name())).append("] !== ").append(accepted)
                            .append(") {\n").append(indent).append(INDENT).append(call).append(indent).append("}\n");
                }
            }
        }
    }

    /**
     * Returns the constructor call of a type with the bound attributes (the constructor applies the defaults of the
     * others); lists of {@code each} are built by statements appended to {@code body} first.
     */
    private String construct(final TypeDefinition type, final List<TckBindings.Member> members, final String json,
                             final @Nullable String parent, final int depth, final StringBuilder body,
                             final String indent, final TsImports imports, final TsContext context) {
        return construct(type, members, json, parent, depth, body, indent, imports, context, null);
    }

    /**
     * The constructor call of a type; with {@code chunk} the attribute it splits takes the parameter {@code chunk}
     * of the builder when it is not {@code null}.
     */
    private String construct(final TypeDefinition type, final List<TckBindings.Member> members, final String json,
                             final @Nullable String parent, final int depth, final StringBuilder body,
                             final String indent, final TsImports imports, final TsContext context,
                             final TckBindings.@Nullable Chunk chunk) {
        if (!context.isGenerated(type.name()) || !context.isClass(type.name())) {
            throw new IllegalStateException("Type '" + type.name() + "' is not a class of the generated API");
        }
        final List<String> properties = new ArrayList<>();
        for (final FieldDefinition field : type.fields()) {
            final Optional<TckBindings.Member> member = members.stream().filter(m -> field(m)
                    .filter(f -> f.name().equals(field.name())).isPresent()).findFirst();
            if (member.isEmpty()) {
                if (!field.hasAnnotation("nullable") && !field.hasAnnotation("default")) {
                    throw new IllegalStateException("Required attribute '" + field.name() + "' of '" + type.name()
                            + "' is not bound");
                }
                continue; // the constructor applies null or the default
            }
            final String value = switch (member.get()) {
                case TckBindings.Value v when chunk != null && chunk.field().name().equals(field.name()) ->
                        "chunk ?? " + value(field, v, json, parent, imports);
                case TckBindings.Value v -> value(field, v, json, parent, imports);
                case TckBindings.Elements e -> elements(field, e, json, parent, depth, body, indent, imports,
                        context);
                case TckBindings.Nested n -> nested(field, n, json, parent, depth, body, indent, imports, context);
                case TckBindings.Request r -> wrap(field, "this.#requests.build(this.#runtime.object(" + json + ", "
                        + TsLiterals.quote(r.path().toString()) + "))", r.path().toString(), imports);
                default -> throw new IllegalStateException("not an attribute: " + member.get());
            };
            properties.add(field.name() + ": " + value);
        }
        final String name = imports.value(type.name());
        if (properties.isEmpty()) {
            return "new " + name + "({})";
        }
        final String propertyIndent = "\n" + indent + INDENT;
        return "new " + name + "({" + propertyIndent + String.join("," + propertyIndent, properties) + "\n" + indent
                + "})";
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

    /** A bound value: the first present source, then the default, {@code null} or the check that it is present. */
    private static String value(final FieldDefinition field, final TckBindings.Value value, final String json,
                                final @Nullable String parent, final TsImports imports) {
        return wrap(field, lookup(value, json, parent), value.sources().stream()
                .map(s -> s.path() != null ? s.path().toString() : "\"" + s.literal() + "\"")
                .collect(Collectors.joining(" | ")), imports);
    }

    /** A possibly absent value: the default, {@code null} or the check that it is present. */
    private static String wrap(final FieldDefinition field, final String value, final String parameters,
                               final TsImports imports) {
        if (field.hasAnnotation("default")) {
            return "this.#runtime.or(" + value + ", " + TsLiterals.expression(field.annotation("default")
                    .orElseThrow().arguments().getFirst(), field.type(), imports) + ")";
        }
        if (field.hasAnnotation("nullable")) {
            return value;
        }
        return "this.#runtime.required(" + value + ", " + TsLiterals.quote(parameters) + ")";
    }

    /** The lookup of the sources: one {@code value} per JSON object, the first present one wins. */
    private static String lookup(final TckBindings.Value value, final String json, final @Nullable String parent) {
        final List<String> groups = new ArrayList<>();
        String currentObject = null;
        List<String> current = new ArrayList<>();
        for (final TckBindings.Source source : value.sources()) {
            final String converter = converter(source.converter(), value.collection());
            if (source.path() == null) {
                if (!current.isEmpty()) {
                    groups.add("this.#runtime.value(" + currentObject + ", [" + String.join(", ", current) + "])");
                    current = new ArrayList<>();
                }
                currentObject = null;
                groups.add("(" + converter + ")(" + TsLiterals.quote(Objects.requireNonNull(source.literal())) + ")");
                continue;
            }
            final String object = source.path().parent() ? Objects.requireNonNull(parent,
                    "'^' outside of 'each'") : json;
            if (!object.equals(currentObject) && !current.isEmpty()) {
                groups.add("this.#runtime.value(" + currentObject + ", [" + String.join(", ", current) + "])");
                current = new ArrayList<>();
            }
            currentObject = object;
            current.add("{ path: " + TsLiterals.quote(String.join(".", source.path().segments()))
                    + ", converter: " + converter + " }");
        }
        if (!current.isEmpty()) {
            groups.add("this.#runtime.value(" + currentObject + ", [" + String.join(", ", current) + "])");
        }
        String lookup = groups.getLast();
        for (int i = groups.size() - 2; i >= 0; i--) {
            lookup = "this.#runtime.or(" + groups.get(i) + ", " + lookup + ")";
        }
        return lookup;
    }

    /** The converter as function: the method of the catalogue, or applied to every element of a JSON list. */
    private static String converter(final Converter converter, final TckBindings.Collection collection) {
        final String single = "this.#convert." + converter.id() + "(element)";
        return switch (collection) {
            case NONE -> "(json) => this.#convert." + converter.id() + "(json)";
            case LIST -> "(json) => list(json, (element) => " + single + ")";
            case SET -> "(json) => set(json, (element) => " + single + ")";
        };
    }

    /**
     * A list built with {@code each}: nested loops over the generators (objects of a JSON list, or the values of a
     * JSON list bound to a name).
     */
    private String elements(final FieldDefinition field, final TckBindings.Elements elements, final String json,
                            final @Nullable String parent, final int depth, final StringBuilder body,
                            final String indent, final TsImports imports, final TsContext context) {
        final String list = TsNames.local(field.name()) + (depth > 1 ? String.valueOf(depth) : "");
        final String elementType = imports.type(elements.elementType().name());
        body.append(indent).append("const ").append(list).append(": ").append(elementType).append("[] = [];\n");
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
                body.append(inner).append("for (const ").append(element).append(" of this.#runtime.objects(")
                        .append(owner).append(", ").append(TsLiterals.quote(generator.path().first())).append(")) {\n");
                inner += INDENT;
                if (generator.path().segments().size() == 1) {
                    body.append(inner).append("const ").append(item).append(" = ").append(element).append(";\n");
                } else {
                    body.append(inner).append("const ").append(item).append(" = this.#runtime.object(").append(element)
                            .append(", ").append(TsLiterals.quote(generator.path().rest().toString())).append(");\n")
                            .append(inner).append("if (").append(item).append(" === null) {\n")
                            .append(inner).append(INDENT).append("continue;\n")
                            .append(inner).append("}\n");
                }
                scope = item;
                enclosing = element;
            } else {
                final String value = "value" + suffix;
                final String next = "scope" + suffix;
                body.append(inner).append("for (const ").append(value).append(" of elements(this.#runtime.value(")
                        .append(owner).append(", [{ path: ")
                        .append(TsLiterals.quote(String.join(".", generator.path().segments())))
                        .append(", converter: (json) => json }]), ").append(generator.optional()).append(")) {\n");
                inner += INDENT;
                body.append(inner).append("const ").append(next).append(" = withName(").append(scope).append(", ")
                        .append(TsLiterals.quote(generator.name())).append(", ").append(value).append(");\n");
                scope = next;
            }
        }
        rejectUnsupported(elements.members(), scope, body, inner);
        final String construction = construct(elements.elementType(), elements.members(), scope, enclosing,
                depth + 1, body, inner, imports, context);
        body.append(inner).append(list).append(".push(").append(construction).append(");\n");
        for (int i = elements.generators().size() - 1; i >= 0; i--) {
            body.append(indent).append(INDENT.repeat(i)).append("}\n");
        }
        return list;
    }

    /** A nested object: the variant selected by the presence of its parameter. */
    private String nested(final FieldDefinition field, final TckBindings.Nested nested, final String json,
                          final @Nullable String parent, final int depth, final StringBuilder body,
                          final String indent, final TsImports imports, final TsContext context) {
        String scope = json;
        String enclosing = parent;
        if (nested.path() != null) {
            scope = TsNames.local(field.name()) + "Json" + depth;
            body.append(indent).append("const ").append(scope).append(" = this.#runtime.object(")
                    .append(nested.path().parent() ? Objects.requireNonNull(parent, "'^' outside of 'each'") : json)
                    .append(", ").append(TsLiterals.quote(String.join(".", nested.path().segments()))).append(");\n");
            enclosing = json;
        }
        final String target = nested.path() != null ? scope + "!" : scope;
        String expression = "null";
        for (int i = nested.variants().size() - 1; i >= 0; i--) {
            final TckBindings.Variant variant = nested.variants().get(i);
            final String construction = construct(variant.type(), variant.members(), target, enclosing, depth + 1,
                    body, indent, imports, context);
            expression = variant.when() == null ? construction
                    : "(" + present(variant.when().parent() ? Objects.requireNonNull(enclosing) : target,
                    new Binding.Path(false, variant.when().segments())) + " ? " + construction + " : "
                    + expression + ")";
        }
        if (nested.path() != null) {
            expression = "(" + scope + " === null ? null : " + expression + ")";
        }
        return wrap(field, expression, nested.path() != null ? nested.path().toString()
                : nested.variants().stream().filter(v -> v.when() != null).map(v -> v.when().toString()).collect(Collectors.joining(" | ")),
                imports);
    }

    /** The access to a result value: properties, null-safe after a nullable attribute. */
    private static String access(final String root, final List<FieldDefinition> fields) {
        final StringBuilder code = new StringBuilder(root);
        boolean optional = false;
        for (final FieldDefinition field : fields) {
            code.append(optional ? "?." : ".").append(field.name());
            optional |= field.hasAnnotation("nullable");
        }
        return code.toString();
    }

    // --- common transaction parameters ---------------------------------------------------------------

    private GeneratedFile commonClass(final Optional<TckBindings.Resolved> common, final TsContext context) {
        final TsImports imports = new TsImports(context, "", SERVER + "/src", "CommonBindings");
        final String transaction = imports.type(new QualifiedName("consensusnode.transactions", "Transaction"));
        final String indent = INDENT + INDENT;
        final StringBuilder body = new StringBuilder();
        if (common.isPresent()) {
            for (final String line : common.get().binding().documentation().lines().toList()) {
                body.append(indent).append("// ").append(line).append('\n');
            }
            rejectUnsupported(common.get().members(), "params", body, indent);
            for (final TckBindings.Member member : common.get().members()) {
                if (member instanceof TckBindings.Value value) {
                    final String name = TsNames.local(value.field().name());
                    body.append(indent).append("const ").append(name).append(" = ")
                            .append(lookup(value, "params", null)).append(";\n")
                            .append(indent).append("if (").append(name).append(" !== null) {\n")
                            .append(indent).append(INDENT).append("transaction.").append(value.field().name())
                            .append(" = ").append(name).append(";\n")
                            .append(indent).append("}\n");
                }
            }
        }
        final String bodyText = body.toString();
        final StringBuilder code = new StringBuilder()
                .append("/** The common transaction parameters (`").append(TckSpecifications.COMMON)
                .append("`) of all transactions. */\n")
                .append("export class CommonBindings {\n\n")
                .append(fields(bodyText, false, false))
                .append(INDENT).append("/** Creates the common transaction parameters. */\n")
                .append(INDENT).append("constructor(runtime: TckRuntime) {\n")
                .append(INDENT).append(INDENT).append("this.#runtime = runtime;\n");
        if (bodyText.contains("this.#convert")) {
            code.append(INDENT).append(INDENT).append("this.#convert = runtime.converters;\n");
        }
        code.append(INDENT).append("}\n\n")
                .append(INDENT).append("/** Applies the common transaction parameters (`null` if none are sent). */\n")
                .append(INDENT).append("apply(transaction: ").append(transaction)
                .append("<any, any>, params: JsonObject | null): void {\n")
                .append(indent).append("if (params === null) {\n")
                .append(indent).append(INDENT).append("return;\n")
                .append(indent).append("}\n")
                .append(bodyText.isEmpty() ? indent + "void this.#runtime;\n" : bodyText)
                .append(INDENT).append("}\n")
                .append("}\n");
        for (final String name : List.of("TckRuntime", "Converters", "JsonObject")) {
            imports.external(contractPackage(), name, false);
        }
        return new GeneratedFile(SERVER + "/src/CommonBindings.ts", TsGenerator.HEADER + "\n"
                + imports.render(code.toString()) + "\n" + code);
    }

    /** The registry of the transaction builders, for transactions that are part of another request. */
    private GeneratedFile requestsModule(final TsContext context) {
        final TsImports imports = new TsImports(context, "", SERVER + "/src", "Requests");
        final String transaction = imports.type(new QualifiedName("consensusnode.transactions", "Transaction"));
        imports.external(contractPackage(), "JsonObject", false);
        imports.external(contractPackage(), "TckRuntime", false);
        final String code = """
                /**
                 * The builders of the transactions of all bindings, for a transaction that is part of another request
                 * (`request` in the bindings, e.g. the scheduled transaction of a schedule).
                 */
                export class Requests {

                    readonly #runtime: TckRuntime;
                    readonly #builders = new Map<string, (params: JsonObject) => $T<any, any>>();

                    /** Creates the registry. */
                    constructor(runtime: TckRuntime) {
                        this.#runtime = runtime;
                    }

                    /** Registers the builder of the transaction of a method. */
                    put(method: string, builder: (params: JsonObject) => $T<any, any>): void {
                        this.#builders.set(method, builder);
                    }

                    /**
                     * Builds the transaction of a nested request (`method` and `params`) without sending it; `null` if the
                     * request is absent.
                     */
                    build(request: JsonObject | null): $T<any, any> | null {
                        if (request === null) {
                            return null;
                        }
                        const method = String(request["method"]);
                        const builder = this.#builders.get(method);
                        if (builder === undefined) {
                            throw new RangeError(`not a transaction method of the bindings: ${method}`);
                        }
                        return builder(this.#runtime.object(request, "params") ?? {});
                    }
                }
                """.replace("$T", transaction);
        return new GeneratedFile(SERVER + "/src/Requests.ts", TsGenerator.HEADER + "\n" + imports.render(code)
                + "\n" + code);
    }

    /** The helpers of the generated bindings. */
    private static final String BINDING_SUPPORT = """

            import type { JsonObject } from "@hiero/tck-contract";

            /** Returns the elements of a JSON list; an absent list is empty, or one element `null` if optional. */
            export function elements(json: unknown, optional: boolean): ReadonlyArray<unknown> {
                if (json === null || json === undefined) {
                    return optional ? [null] : [];
                }
                if (!Array.isArray(json)) {
                    throw new TypeError(`not a JSON list: ${String(json)}`);
                }
                return json as ReadonlyArray<unknown>;
            }

            /**
             * Splits bytes into chunks of at most `size` bytes, for the transactions of a `chunk` binding. Empty bytes are
             * one empty chunk, so that one transaction is still sent; absent bytes are one `null` chunk, with which the
             * builder reads the value as without `chunk` (its default, or the error that it is missing).
             */
            export function chunks(value: Uint8Array | null, size: number | null, max: number | null): (Uint8Array | null)[] {
                if (size === null || size < 1) {
                    throw new RangeError(`the size of a chunk must be at least 1, but is ${String(size)}`);
                }
                if (max === null || max < 1) {
                    throw new RangeError(`the maximum number of chunks must be at least 1, but is ${String(max)}`);
                }
                if (value === null) {
                    return [null];
                }
                const parts: Uint8Array[] = [];
                for (let start = 0; start < value.length || parts.length === 0; start += size) {
                    parts.push(value.slice(start, Math.min(value.length, start + size)));
                }
                if (parts.length > max) {
                    throw new RangeError(`the contents need ${parts.length} chunks of ${size} bytes, but at most ${max} are allowed`);
                }
                return parts;
            }

            /** Converts every element of a JSON list. */
            export function list<T>(json: unknown, converter: (json: unknown) => T): T[] {
                return elements(json, false).map((element) => converter(element));
            }

            /**
             * Converts every element of a JSON list, or a single JSON value as list of one element (the conditions of a
             * repeated query parameter).
             */
            export function values<T>(json: unknown, converter: (json: unknown) => T): T[] {
                return Array.isArray(json) ? list(json, converter) : [converter(json)];
            }

            /** Converts every element of a JSON list into a set (in the order of the list). */
            export function set<T>(json: unknown, converter: (json: unknown) => T): Set<T> {
                return new Set(list(json, converter));
            }

            /** Converts every value into JSON. */
            export function toJson<T>(values: Iterable<T>, converter: (value: T) => unknown): unknown[] {
                return Array.from(values, (value) => converter(value));
            }

            /** Returns a JSON object with a name bound to a value (absent if the value is `null`). */
            export function withName(json: JsonObject, name: string, value: unknown): JsonObject {
                const result: Record<string, unknown> = { ...json };
                if (value === null || value === undefined) {
                    delete result[name];
                } else {
                    result[name] = value;
                }
                return result;
            }
            """;

    // --- server module and packages ------------------------------------------------------------------

    private GeneratedFile serverModule(final List<String> classes) {
        final StringBuilder code = new StringBuilder(TsGenerator.HEADER).append('\n')
                .append("import type { Handler, TckRuntimeModule, TckServer } from \"").append(contractPackage())
                .append("\";\n")
                .append("import { CommonBindings } from \"./CommonBindings.js\";\n")
                .append("import { Requests } from \"./Requests.js\";\n");
        classes.stream().sorted().forEach(c -> code.append("import { ").append(c).append(" } from \"./").append(c)
                .append(".js\";\n"));
        code.append('\n')
                .append("/** The package of the runtime; `TCK_RUNTIME` selects another one. */\n")
                .append("const RUNTIME: string = process.env[\"TCK_RUNTIME\"] ?? \"").append(runtimePackage())
                .append("\";\n\n")
                .append("/**\n")
                .append(" * Creates the server with all methods and the runtime. The runtime is loaded at runtime: the server\n")
                .append(" * is compiled against the contract only.\n")
                .append(" *\n")
                .append(" * @returns the server, not started\n")
                .append(" */\n")
                .append("export async function createServer(): Promise<TckServer> {\n")
                .append(INDENT).append("const module = (await import(RUNTIME)) as TckRuntimeModule;\n")
                .append(INDENT).append("const runtime = module.createRuntime();\n")
                .append(INDENT).append("const common = new CommonBindings(runtime);\n")
                .append(INDENT).append("const requests = new Requests(runtime);\n")
                .append(INDENT).append("const methods = new Map<string, Handler>();\n");
        classes.forEach(c -> code.append(INDENT).append("new ").append(c)
                .append("(runtime, common, requests).register(methods);\n"));
        code.append(INDENT).append("return runtime.server(methods);\n")
                .append("}\n");
        return new GeneratedFile(SERVER + "/src/server.ts", code.toString());
    }

    /** The packages a package imports (API packages, support, contract), from its generated sources. */
    private static SortedSet<String> imported(final List<GeneratedFile> files, final String directory) {
        final SortedSet<String> packages = new TreeSet<>();
        for (final GeneratedFile file : files) {
            if (file.path().startsWith(directory + "/src/")) {
                final Matcher matcher = PACKAGE_IMPORT.matcher(file.content());
                while (matcher.find()) {
                    packages.add(matcher.group(1));
                }
            }
        }
        return packages;
    }

    private GeneratedFile packageJson(final String directory, final String name, final String description,
                                      final List<GeneratedFile> files, final List<String> more, final String main) {
        final SortedSet<String> dependencies = imported(files, directory);
        dependencies.addAll(more);
        return new GeneratedFile(directory + "/package.json", "{ \"//\": \"" + TsGenerator.MARKER + "\",\n"
                + "  \"name\": \"" + config.scope() + "/" + name + "\",\n"
                + "  \"version\": \"" + config.version() + "\",\n"
                + "  \"description\": \"" + description + "\",\n"
                + "  \"type\": \"module\",\n"
                + "  \"exports\": {\n"
                + "    \".\": {\n"
                + "      \"types\": \"./dist/" + main.replace(".js", ".d.ts") + "\",\n"
                + "      \"default\": \"./dist/" + main + "\"\n"
                + "    }\n"
                + "  },\n"
                + "  \"files\": [\"dist\"],\n"
                + "  \"dependencies\": {\n"
                + dependencies.stream().map(d -> "    \"" + d + "\": \"" + config.version() + "\"")
                .collect(Collectors.joining(",\n")) + "\n"
                + "  }\n"
                + "}\n");
    }

    /**
     * The project of a package: it extends the base configuration of the generated API and references the projects of
     * the packages it imports (never the runtime).
     */
    private GeneratedFile tsconfig(final String directory, final List<GeneratedFile> files,
                                   final List<String> more) {
        final List<String> references = new ArrayList<>();
        for (final String imported : imported(files, directory)) {
            final String name = imported.substring(imported.indexOf('/') + 1);
            if (imported.equals(TsNames.supportPackage(config))) {
                final String support = TsNames.supportDirectory(config, "");
                references.add(support.startsWith("/") ? support : path(apiFromPackage() + "/" + support));
            } else if (!imported.equals(contractPackage()) && !imported.equals(runtimePackage())) {
                references.add(path(apiFromPackage() + "/" + TsNames.packageDirectory(name)));
            }
        }
        references.addAll(more);
        return new GeneratedFile(directory + "/tsconfig.json", "// " + TsGenerator.MARKER + "\n"
                + "{\n"
                + "  \"extends\": \"" + path(apiFromPackage() + "/tsconfig.base.json") + "\",\n"
                + "  \"compilerOptions\": {\n"
                + "    \"rootDir\": \"src\",\n"
                + "    \"outDir\": \"dist\"\n"
                + "  },\n"
                + "  \"include\": [\"src\"],\n"
                + "  \"references\": [\n"
                + references.stream().map(r -> "    { \"path\": \"" + r + "\" }").collect(Collectors.joining(",\n"))
                + "\n  ]\n"
                + "}\n");
    }

    /** The directory of the generated API workspace from the directory of a package of the output. */
    private String apiFromPackage() {
        return api.startsWith("/") ? api : "../" + api;
    }

    /** A normalized path ({@code ../../generated/../support} becomes {@code ../../support}). */
    private static String path(final String path) {
        return Path.of(path).normalize().toString().replace('\\', '/');
    }
}
