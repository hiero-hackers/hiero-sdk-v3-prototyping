package org.hiero.sdk.v3.metalang.parser;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.hiero.sdk.v3.metalang.ast.Annotation;
import org.hiero.sdk.v3.metalang.ast.Comment;
import org.hiero.sdk.v3.metalang.ast.Declaration;
import org.hiero.sdk.v3.metalang.ast.EnumValue;
import org.hiero.sdk.v3.metalang.ast.Expression;
import org.hiero.sdk.v3.metalang.ast.Field;
import org.hiero.sdk.v3.metalang.ast.Instance;
import org.hiero.sdk.v3.metalang.ast.Literal;
import org.hiero.sdk.v3.metalang.ast.Method;
import org.hiero.sdk.v3.metalang.ast.MethodSyntax;
import org.hiero.sdk.v3.metalang.ast.Parameter;
import org.hiero.sdk.v3.metalang.ast.Requires;
import org.hiero.sdk.v3.metalang.ast.SchemaFile;
import org.hiero.sdk.v3.metalang.ast.Statement;
import org.hiero.sdk.v3.metalang.ast.TestCase;
import org.hiero.sdk.v3.metalang.ast.TestValues;
import org.hiero.sdk.v3.metalang.ast.TypeParameter;
import org.hiero.sdk.v3.metalang.ast.TypeRef;
import org.hiero.sdk.v3.metalang.diagnostic.SourceLocation;
import org.hiero.sdk.v3.metalang.grammar.MetaLangLexer;
import org.hiero.sdk.v3.metalang.grammar.MetaLangParser;
import org.hiero.sdk.v3.metalang.semantic.NetworkLimits;
import org.hiero.sdk.v3.metalang.source.SchemaSource;

/**
 * Converts an ANTLR parse tree into the immutable AST. Must only be called for parse trees without
 * syntax errors.
 */
final class AstBuilder {

    private final SchemaSource source;
    private final CommonTokenStream tokens;
    /** Whether a test is built: its strings know the escapes of the test language ({@code \\n}, {@code \\u{1F600}}). */
    private boolean testStrings;

    AstBuilder(final SchemaSource source, final CommonTokenStream tokens) {
        this.source = Objects.requireNonNull(source, "source must not be null");
        this.tokens = Objects.requireNonNull(tokens, "tokens must not be null");
    }

    SchemaFile build(final MetaLangParser.SchemaContext ctx) {
        final MetaLangParser.NamespaceDeclContext ns = ctx.namespaceDecl();
        final List<Requires> requires = ctx.requiresDecl().stream().map(this::requires).toList();
        final List<Declaration> declarations = ctx.topLevelDecl().stream().map(this::declaration).toList();
        return new SchemaFile(qualifiedName(ns.qualifiedName()), requires, declarations, comments(),
                location(ns.start), source.description(), source.descriptionLine(), List.of(), List.of(), List.of(),
                List.of());
    }

    /**
     * Builds the default instances of a "## Default Instances for Testing" block.
     *
     * @param ctx the parse tree
     * @return the default instances in source order
     */
    List<Instance> instances(final MetaLangParser.InstancesContext ctx) {
        return ctx.instanceDecl().stream().map(d -> new Instance(typeRef(d.typeRef()), expression(d.expression()),
                documentation(d), location(d.INSTANCE().getSymbol()))).toList();
    }

    /**
     * Builds the named test values of a "## Default Instances for Testing" block.
     *
     * @param ctx the parse tree
     * @return the named test values in source order
     */
    List<TestValues> values(final MetaLangParser.InstancesContext ctx) {
        // named test values are expressions of the test language: its string escapes (newline, tab, code point) apply
        final boolean previous = testStrings;
        testStrings = true;
        try {
            return ctx.valuesDecl().stream().map(d -> new TestValues(identifier(d.identifier()), typeRef(d.typeRef()),
                    expression(d.expression()), documentation(d), location(d.VALUES().getSymbol()))).toList();
        } finally {
            testStrings = previous;
        }
    }

    /**
     * Builds the tests of a {@code tests} block.
     *
     * @param ctx the parse tree
     * @return the tests in source order
     */
    List<TestCase> tests(final MetaLangParser.TestsContext ctx) {
        testStrings = true;
        return ctx.testDecl().stream().map(t -> new TestCase(unquote(t.STRING().getText()),
                annotations(t.annotation()), statements(t.block()), documentation(t),
                location(t.TEST().getSymbol()))).toList();
    }

    /** The statements of a block, with the comments between them (and before the closing brace) in order. */
    private List<Statement> statements(final MetaLangParser.BlockContext ctx) {
        final List<Statement> result = new ArrayList<>();
        int previousLine = -1; // no statement before the first one: a comment behind `{` is no trailing comment
        for (final MetaLangParser.StatementContext statement : ctx.statement()) {
            comments(statement.start.getTokenIndex(), previousLine, result);
            result.add(statement(statement));
            previousLine = statement.stop.getLine();
        }
        comments(ctx.RBRACE().getSymbol().getTokenIndex(), previousLine, result);
        return result;
    }

    /** The comments in front of a token, one {@link Statement.Comment} per line. */
    private void comments(final int tokenIndex, final int previousLine, final List<Statement> out) {
        final List<Token> comments = tokens.getHiddenTokensToLeft(tokenIndex, MetaLangLexer.HIDDEN);
        if (comments == null) {
            return;
        }
        for (final Token comment : comments) {
            final boolean trailing = comment.getLine() == previousLine;
            final List<String> lines = commentText(comment).lines().toList();
            for (int i = 0; i < lines.size(); i++) {
                out.add(new Statement.Comment(lines.get(i), trailing && i == 0, location(comment)));
            }
        }
    }

    private Statement statement(final MetaLangParser.StatementContext ctx) {
        if (ctx.letStatement() != null) {
            final MetaLangParser.LetStatementContext let = ctx.letStatement();
            return new Statement.Let(identifier(let.identifier()), let.typeRef() == null ? null : typeRef(let.typeRef()),
                    expression(let.expression()), location(let.LET().getSymbol()));
        }
        if (ctx.ifStatement() != null) {
            return ifStatement(ctx.ifStatement());
        }
        if (ctx.forStatement() != null) {
            final MetaLangParser.ForStatementContext loop = ctx.forStatement();
            return new Statement.For(identifier(loop.identifier()), expression(loop.expression()),
                    statements(loop.block()), location(loop.FOR().getSymbol()));
        }
        final MetaLangParser.ExpressionStatementContext evaluate = ctx.expressionStatement();
        return new Statement.Evaluate(annotations(evaluate.annotation()), expression(evaluate.expression()),
                location(evaluate.start));
    }

    private Statement.If ifStatement(final MetaLangParser.IfStatementContext ctx) {
        final List<Statement> otherwise;
        if (ctx.ifStatement() != null) {
            otherwise = List.of(ifStatement(ctx.ifStatement()));
        } else if (ctx.block().size() > 1) {
            otherwise = statements(ctx.block(1));
        } else {
            otherwise = List.of();
        }
        return new Statement.If(expression(ctx.expression()), statements(ctx.block(0)), otherwise,
                location(ctx.IF().getSymbol()));
    }

    private Expression expression(final MetaLangParser.ExpressionContext ctx) {
        final SourceLocation location = location(ctx.start);
        return switch (ctx) {
            case MetaLangParser.IndexExpressionContext i -> new Expression.Index(expression(i.expression(0)),
                    expression(i.expression(1)), location(i.LBRACK().getSymbol()));
            case MetaLangParser.NegateExpressionContext n -> negate(n);
            case MetaLangParser.MultiplicativeExpressionContext b -> binary(b.op, b.expression(0), b.expression(1));
            case MetaLangParser.AdditiveExpressionContext b -> binary(b.op, b.expression(0), b.expression(1));
            case MetaLangParser.ComparisonExpressionContext b -> binary(b.op, b.expression(0), b.expression(1));
            case MetaLangParser.EqualityExpressionContext b -> binary(b.op, b.expression(0), b.expression(1));
            case MetaLangParser.AndExpressionContext b -> binary(b.AND().getSymbol(), b.expression(0),
                    b.expression(1));
            case MetaLangParser.OrExpressionContext b -> binary(b.OR().getSymbol(), b.expression(0), b.expression(1));
            case MetaLangParser.IsExpressionContext i -> is(i);
            case MetaLangParser.MapExpressionContext m -> new Expression.MapValue(m.mapEntry().stream()
                    .map(e -> new Expression.Entry(expression(e.expression(0)), expression(e.expression(1))))
                    .toList(), location);
            case MetaLangParser.ParenthesizedExpressionContext p -> expression(p.expression());
            case MetaLangParser.MethodCallExpressionContext c -> new Expression.MethodCall(expression(c.expression()),
                    identifier(c.identifier()), arguments(c.argumentList()), location(c.identifier().start));
            case MetaLangParser.AccessExpressionContext a -> new Expression.Access(expression(a.expression()),
                    identifier(a.identifier()), location(a.identifier().start));
            case MetaLangParser.DefaultExpressionContext d -> new Expression.Default(
                    d.typeRef() == null ? null : typeRef(d.typeRef()), location);
            case MetaLangParser.ConstructExpressionContext c -> new Expression.Construct(new TypeRef.Named(
                    qualifiedName(c.qualifiedName()), c.typeArguments() == null ? List.of()
                    : c.typeArguments().typeArgument().stream().map(this::typeArgument).toList(), location),
                    arguments(c.argumentList()), location);
            case MetaLangParser.CallExpressionContext c -> new Expression.Call(qualifiedName(c.qualifiedName()),
                    arguments(c.argumentList()), location);
            case MetaLangParser.ListExpressionContext l -> new Expression.ListValue(
                    l.expression().stream().map(this::expression).toList(), location);
            case MetaLangParser.StringExpressionContext s -> new Expression.Value(new Literal.StringLiteral(
                    testStrings ? unquoteTest(s.STRING().getText()) : unquote(s.STRING().getText()), location),
                    location);
            case MetaLangParser.NumberExpressionContext n -> new Expression.Value(
                    new Literal.NumberLiteral(n.NUMBER().getText(), location), location);
            case MetaLangParser.NameExpressionContext n -> new Expression.Value(
                    new Literal.NameLiteral(qualifiedName(n.qualifiedName()), location), location);
            default -> throw new IllegalStateException("Unexpected expression: " + ctx.getClass());
        };
    }

    /** A negated number literal stays a literal ({@code -7}), so that default instances keep their negative numbers. */
    private Expression negate(final MetaLangParser.NegateExpressionContext ctx) {
        final SourceLocation location = location(ctx.MINUS().getSymbol());
        if (ctx.expression() instanceof MetaLangParser.NumberExpressionContext number) {
            return new Expression.Value(new Literal.NumberLiteral("-" + number.NUMBER().getText(), location), location);
        }
        return new Expression.Negate(expression(ctx.expression()), location);
    }

    private Expression binary(final Token operator, final MetaLangParser.ExpressionContext left,
                              final MetaLangParser.ExpressionContext right) {
        final Expression.Operator op = switch (operator.getType()) {
            case MetaLangLexer.STAR -> Expression.Operator.MULTIPLY;
            case MetaLangLexer.SLASH -> Expression.Operator.DIVIDE;
            case MetaLangLexer.PERCENT -> Expression.Operator.REMAINDER;
            case MetaLangLexer.PLUS -> Expression.Operator.ADD;
            case MetaLangLexer.MINUS -> Expression.Operator.SUBTRACT;
            case MetaLangLexer.LT -> Expression.Operator.LESS;
            case MetaLangLexer.LE -> Expression.Operator.LESS_OR_EQUAL;
            case MetaLangLexer.GT -> Expression.Operator.GREATER;
            case MetaLangLexer.GE -> Expression.Operator.GREATER_OR_EQUAL;
            case MetaLangLexer.EQ -> Expression.Operator.EQUAL;
            case MetaLangLexer.NEQ -> Expression.Operator.NOT_EQUAL;
            case MetaLangLexer.AND -> Expression.Operator.AND;
            case MetaLangLexer.OR -> Expression.Operator.OR;
            default -> throw new IllegalStateException("Unexpected operator: " + operator.getText());
        };
        return new Expression.Binary(op, expression(left), expression(right), location(operator));
    }

    /** {@code a is null} is a null check, every other {@code a is Name} a type check. */
    private Expression is(final MetaLangParser.IsExpressionContext ctx) {
        final SourceLocation location = location(ctx.IS().getSymbol());
        final TypeRef type = typeRef(ctx.typeRef());
        final boolean negated = ctx.NOT() != null;
        if (type instanceof TypeRef.Named named && named.name().equals("null") && named.arguments().isEmpty()) {
            return new Expression.IsNull(expression(ctx.expression()), negated, location);
        }
        return new Expression.IsType(expression(ctx.expression()), type, negated, location);
    }

    private List<Expression.Argument> arguments(final MetaLangParser.ArgumentListContext ctx) {
        return ctx == null ? List.of() : ctx.argument().stream().map(a -> new Expression.Argument(
                identifier(a.identifier()), expression(a.expression()), location(a.start))).toList();
    }

    // --- top level -------------------------------------------------------------------------------

    private Requires requires(final MetaLangParser.RequiresDeclContext ctx) {
        final MetaLangParser.RequiresListContext list = ctx.requiresList();
        final boolean wildcard = list.STAR() != null;
        final List<String> types = list.identifier().stream().map(this::identifier).toList();
        return new Requires(qualifiedName(ctx.qualifiedName()), types, wildcard, location(ctx.start));
    }

    private Declaration declaration(final MetaLangParser.TopLevelDeclContext ctx) {
        if (ctx.constantDecl() != null) {
            return constant(ctx.constantDecl());
        }
        if (ctx.enumDecl() != null) {
            return enumType(ctx.enumDecl());
        }
        if (ctx.complexTypeDecl() != null) {
            return complexType(ctx.complexTypeDecl());
        }
        return function(ctx.functionDecl());
    }

    private Declaration.Constant constant(final MetaLangParser.ConstantDeclContext ctx) {
        return new Declaration.Constant(identifier(ctx.identifier()), annotations(ctx.annotation()),
                documentation(ctx), typeRef(ctx.typeRef()), literal(ctx.literal()), location(ctx.CONSTANT().getSymbol()));
    }

    private Declaration.ComplexType complexType(final MetaLangParser.ComplexTypeDeclContext ctx) {
        final List<TypeParameter> typeParameters = typeParameters(ctx.typeParameters());
        final List<Field> fields = new ArrayList<>();
        final List<Method> methods = new ArrayList<>();
        for (final MetaLangParser.MemberContext member : ctx.typeBody().member()) {
            if (member.fieldDecl() != null) {
                fields.add(field(member.fieldDecl()));
            } else {
                methods.add(method(member.methodDecl()));
            }
        }
        return new Declaration.ComplexType(identifier(ctx.identifier()), annotations(ctx.annotation()),
                documentation(ctx), ctx.ABSTRACTION() != null, ctx.TYPE() != null, typeParameters,
                supertypes(ctx.extendsClause()), fields, methods, location(ctx.identifier().start));
    }

    private Declaration.EnumType enumType(final MetaLangParser.EnumDeclContext ctx) {
        final List<EnumValue> values = new ArrayList<>();
        final List<Field> fields = new ArrayList<>();
        final List<Method> methods = new ArrayList<>();
        for (final MetaLangParser.EnumEntryContext entry : ctx.enumEntry()) {
            switch (entry) {
                case MetaLangParser.EnumValueContext value -> values.add(new EnumValue(
                        identifier(value.identifier()), value.literal().stream().map(this::literal).toList(),
                        annotations(value.annotation()), documentation(value),
                        location(value.identifier().start)));
                case MetaLangParser.EnumFieldContext field -> fields.add(field(field.fieldDecl()));
                case MetaLangParser.EnumMethodContext method -> methods.add(method(method.returningMethodDecl()));
                default -> throw new IllegalStateException("Unexpected enum entry: " + entry.getClass());
            }
        }
        return new Declaration.EnumType(identifier(ctx.identifier()), annotations(ctx.annotation()),
                documentation(ctx), parameters(ctx.parameterList()), supertypes(ctx.extendsClause()), values, fields, methods,
                location(ctx.identifier().start));
    }

    private Declaration.Function function(final MetaLangParser.FunctionDeclContext ctx) {
        final List<Parameter> parameters = parameters(ctx.parameterList());
        final Method method = new Method(identifier(ctx.identifier()), annotations(ctx.annotation()),
                typeRef(ctx.typeRef()), typeParameters(ctx.typeParameters()), parameters,
                MethodSyntax.CLASSIC, withNetworkLimits(documentation(ctx), parameters), location(ctx.identifier().start));
        return new Declaration.Function(method);
    }

    // --- members ---------------------------------------------------------------------------------

    private Field field(final MetaLangParser.FieldDeclContext ctx) {
        final List<Annotation> annotations = annotations(ctx.annotation());
        final TypeRef type = typeRef(ctx.typeRef());
        final String documentation = NetworkLimits.sentence(annotations, type, false, null)
                .map(sentence -> NetworkLimits.append(documentation(ctx), sentence))
                .orElseGet(() -> documentation(ctx));
        return new Field(identifier(ctx.identifier()), annotations, type, documentation,
                location(ctx.identifier().start));
    }

    /**
     * The documentation of a method or function with the limits configured by the network of its parameters
     * ({@code @@configuredByNetwork}), one sentence per parameter.
     */
    private static String withNetworkLimits(final String documentation, final List<Parameter> parameters) {
        String result = documentation;
        for (final Parameter parameter : parameters) {
            final java.util.Optional<String> sentence = NetworkLimits.sentence(parameter.annotations(),
                    parameter.type(), parameter.varargs(), parameter.name());
            if (sentence.isPresent()) {
                result = NetworkLimits.append(result, sentence.get());
            }
        }
        return result;
    }

    private Method method(final MetaLangParser.MethodDeclContext ctx) {
        return switch (ctx) {
            case MetaLangParser.WithReturnMethodContext m -> method(m.returningMethodDecl());
            case MetaLangParser.NoReturnMethodContext m -> new Method(identifier(m.identifier()),
                    annotations(m.annotation()), new TypeRef.Void(location(m.identifier().start)),
                    typeParameters(m.typeParameters()), parameters(m.parameterList()), MethodSyntax.MISSING_RETURN,
                    withNetworkLimits(documentation(m), parameters(m.parameterList())),
                    location(m.identifier().start));
            default -> throw new IllegalStateException("Unexpected method form: " + ctx.getClass());
        };
    }

    private Method method(final MetaLangParser.ReturningMethodDeclContext ctx) {
        return switch (ctx) {
            case MetaLangParser.ClassicMethodContext m -> new Method(identifier(m.identifier()),
                    annotations(m.annotation()), typeRef(m.typeRef()), typeParameters(m.typeParameters()),
                    parameters(m.parameterList()),
                    MethodSyntax.CLASSIC, withNetworkLimits(documentation(m), parameters(m.parameterList())),
                    location(m.identifier().start));
            case MetaLangParser.TrailingReturnMethodContext m -> new Method(identifier(m.identifier()),
                    annotations(m.annotation()), typeRef(m.typeRef()), typeParameters(m.typeParameters()),
                    parameters(m.parameterList()),
                    MethodSyntax.TRAILING_RETURN, withNetworkLimits(documentation(m), parameters(m.parameterList())),
                    location(m.identifier().start));
            default -> throw new IllegalStateException("Unexpected method form: " + ctx.getClass());
        };
    }

    private List<Parameter> parameters(final MetaLangParser.ParameterListContext ctx) {
        if (ctx == null) {
            return List.of();
        }
        return ctx.parameter().stream()
                .map(p -> new Parameter(identifier(p.identifier()), annotations(p.annotation()), typeRef(p.typeRef()),
                        p.ELLIPSIS() != null, location(p.identifier().start)))
                .toList();
    }

    private List<TypeRef> supertypes(final MetaLangParser.ExtendsClauseContext ctx) {
        return ctx == null ? List.of() : ctx.typeRef().stream().map(this::typeRef).toList();
    }

    // --- types -----------------------------------------------------------------------------------

    private List<TypeParameter> typeParameters(final MetaLangParser.TypeParametersContext ctx) {
        return ctx == null ? List.of() : ctx.typeParameter().stream().map(this::typeParameter).toList();
    }

    private TypeParameter typeParameter(final MetaLangParser.TypeParameterContext ctx) {
        return new TypeParameter(ctx.GENERIC_NAME().getText(), ctx.typeRef() == null ? null : typeRef(ctx.typeRef()),
                location(ctx.start));
    }

    private TypeRef typeRef(final MetaLangParser.TypeRefContext ctx) {
        final SourceLocation location = location(ctx.start);
        if (ctx.functionType() != null) {
            final MetaLangParser.FunctionTypeContext fn = ctx.functionType();
            return new TypeRef.Function(typeRef(fn.typeRef()), identifier(fn.identifier()),
                    parameters(fn.parameterList()), location);
        }
        if (ctx.GENERIC_NAME() != null) {
            return new TypeRef.GenericParameter(ctx.GENERIC_NAME().getText(), location);
        }
        if (ctx.ANY() != null) {
            return new TypeRef.Any(location);
        }
        if (ctx.VOID() != null) {
            return new TypeRef.Void(location);
        }
        final List<TypeRef.TypeArgument> arguments = ctx.typeArguments() == null
                ? List.of()
                : ctx.typeArguments().typeArgument().stream().map(this::typeArgument).toList();
        return new TypeRef.Named(qualifiedName(ctx.qualifiedName()), arguments, location);
    }

    private TypeRef.TypeArgument typeArgument(final MetaLangParser.TypeArgumentContext ctx) {
        return switch (ctx) {
            case MetaLangParser.WildcardArgumentContext w -> new TypeRef.Wildcard(
                    w.typeRef() == null ? null : typeRef(w.typeRef()), location(w.start));
            case MetaLangParser.BoundedGenericArgumentContext b -> new TypeRef.BoundedGeneric(
                    b.GENERIC_NAME().getText(), typeRef(b.typeRef()), location(b.start));
            case MetaLangParser.PlainArgumentContext p -> new TypeRef.Concrete(typeRef(p.typeRef()));
            default -> throw new IllegalStateException("Unexpected type argument: " + ctx.getClass());
        };
    }

    // --- annotations & literals ------------------------------------------------------------------

    private List<Annotation> annotations(final List<MetaLangParser.AnnotationContext> ctxs) {
        return ctxs.stream().map(this::annotation).toList();
    }

    private Annotation annotation(final MetaLangParser.AnnotationContext ctx) {
        final String name = ctx.ANNOTATION_NAME().getText().substring(2);
        final List<Literal> arguments = ctx.annotationArgument().stream()
                .map(a -> a.KEBAB_ID() != null
                        ? new Literal.NameLiteral(a.KEBAB_ID().getText(), location(a.start))
                        : literal(a.literal()))
                .toList();
        return new Annotation(name, arguments, ctx.LPAREN() != null, location(ctx.start));
    }

    private Literal literal(final MetaLangParser.LiteralContext ctx) {
        final SourceLocation location = location(ctx.start);
        return switch (ctx) {
            case MetaLangParser.StringLiteralContext s -> new Literal.StringLiteral(unquote(s.STRING().getText()), location);
            case MetaLangParser.NumberLiteralContext n -> new Literal.NumberLiteral(
                    (n.MINUS() == null ? "" : "-") + n.NUMBER().getText(), location);
            case MetaLangParser.ListLiteralContext l -> new Literal.ListLiteral(
                    l.literal().stream().map(this::literal).toList(), location);
            case MetaLangParser.StructLiteralContext s -> new Literal.StructLiteral(qualifiedName(s.qualifiedName()),
                    s.structEntry().stream()
                            .map(e -> new Literal.StructEntry(identifier(e.identifier()), literal(e.literal())))
                            .toList(),
                    location);
            case MetaLangParser.NameLiteralContext n -> new Literal.NameLiteral(qualifiedName(n.qualifiedName()), location);
            default -> throw new IllegalStateException("Unexpected literal: " + ctx.getClass());
        };
    }

    /**
     * Removes the quotes of a string literal. Only {@code \"} and {@code \\} are unescaped; every other
     * escape sequence is kept verbatim so regular expressions such as {@code "^/[^\s]*$"} survive.
     */
    /**
     * A string literal of a test: the escapes of the test language ({@code \\"}, {@code \\\\}, {@code \\n},
     * {@code \\t}, {@code \\u{1F600}}); any other backslash stays as it is.
     */
    static String unquoteTest(final String quoted) {
        final String body = quoted.substring(1, quoted.length() - 1);
        final StringBuilder result = new StringBuilder(body.length());
        for (int i = 0; i < body.length(); i++) {
            final char c = body.charAt(i);
            final char next = i + 1 < body.length() ? body.charAt(i + 1) : 0;
            if (c != '\\') {
                result.append(c);
            } else if (next == 'n' || next == 't' || next == '"' || next == '\\') {
                result.append(next == 'n' ? '\n' : next == 't' ? '\t' : next);
                i++;
            } else if (next == 'u' && body.startsWith("{", i + 2) && body.indexOf('}', i + 3) > i + 3) {
                final int end = body.indexOf('}', i + 3);
                result.appendCodePoint(Integer.parseInt(body.substring(i + 3, end), 16));
                i = end;
            } else {
                result.append(c);
            }
        }
        return result.toString();
    }

    static String unquote(final String quoted) {
        final String body = quoted.substring(1, quoted.length() - 1);
        final StringBuilder result = new StringBuilder(body.length());
        for (int i = 0; i < body.length(); i++) {
            final char c = body.charAt(i);
            if (c == '\\' && i + 1 < body.length() && (body.charAt(i + 1) == '"' || body.charAt(i + 1) == '\\')) {
                result.append(body.charAt(i + 1));
                i++;
            } else {
                result.append(c);
            }
        }
        return result.toString();
    }

    // --- names -----------------------------------------------------------------------------------

    private String identifier(final MetaLangParser.IdentifierContext ctx) {
        return ctx.getText();
    }

    private String qualifiedName(final MetaLangParser.QualifiedNameContext ctx) {
        return ctx.identifier().stream().map(this::identifier).collect(Collectors.joining("."));
    }

    // --- comments --------------------------------------------------------------------------------

    /**
     * Documentation of a declaration: the contiguous block of comments directly above it (a blank line or another
     * declaration ends the block) followed by a trailing comment on its last line.
     */
    private String documentation(final ParserRuleContext ctx) {
        final List<String> parts = new ArrayList<>();
        final int startIndex = ctx.start.getTokenIndex();
        final List<Token> left = tokens.getHiddenTokensToLeft(startIndex, MetaLangLexer.HIDDEN);
        if (left != null) {
            final int previousLine = previousDefaultTokenLine(startIndex);
            final List<String> block = new ArrayList<>();
            int expectedLine = ctx.start.getLine();
            for (int i = left.size() - 1; i >= 0; i--) {
                final Token comment = left.get(i);
                final int endLine = comment.getLine() + (int) comment.getText().chars().filter(c -> c == '\n').count();
                if (comment.getLine() <= previousLine || endLine < expectedLine - 1) {
                    break; // belongs to the previous declaration, or separated by a blank line
                }
                block.addFirst(commentText(comment));
                expectedLine = comment.getLine();
            }
            parts.addAll(block);
        }
        final Token stop = ctx.stop;
        if (stop != null) {
            final List<Token> right = tokens.getHiddenTokensToRight(stop.getTokenIndex(), MetaLangLexer.HIDDEN);
            if (right != null) {
                right.stream().filter(t -> t.getLine() == stop.getLine()).map(AstBuilder::commentText)
                        .forEach(parts::add);
            }
        }
        return String.join("\n", parts).strip();
    }

    private int previousDefaultTokenLine(final int tokenIndex) {
        for (int i = tokenIndex - 1; i >= 0; i--) {
            final Token token = tokens.get(i);
            if (token.getChannel() == Token.DEFAULT_CHANNEL) {
                return token.getLine();
            }
        }
        return 0;
    }

    private List<Comment> comments() {
        return tokens.getTokens().stream()
                .filter(t -> t.getChannel() == MetaLangLexer.HIDDEN)
                .map(t -> new Comment(commentText(t), location(t)))
                .toList();
    }

    /**
     * Text of a comment without markers. Lines of a block comment are stripped and a leading {@code *} (Javadoc
     * style) is removed.
     */
    static String commentText(final Token token) {
        final String text = token.getText();
        if (text.startsWith("//")) {
            return text.substring(2).strip();
        }
        return String.join("\n", text.substring(2, text.length() - 2).lines()
                .map(String::strip)
                .map(l -> l.startsWith("*") ? l.substring(1).strip() : l)
                .toList()).strip();
    }

    private SourceLocation location(final Token token) {
        return new SourceLocation(source.file(), token.getLine() + source.lineOffset(),
                token.getCharPositionInLine() + 1);
    }
}
