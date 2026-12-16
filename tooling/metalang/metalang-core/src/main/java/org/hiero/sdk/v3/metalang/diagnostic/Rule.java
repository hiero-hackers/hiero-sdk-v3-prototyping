package org.hiero.sdk.v3.metalang.diagnostic;

import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

/**
 * Catalog of all rules the tooling checks. Every {@link Diagnostic} refers to exactly one rule by its
 * stable {@link #id()}. Rule ids are part of the tool's contract (they are used in reports and,
 * later, in per-language exception files) and must not be renamed.
 *
 * <p>The {@link #reference()} points to the section of {@code guidelines/api-guideline.md} (or another
 * document) the rule is derived from.
 */
public enum Rule {

    // --- Markdown document structure -------------------------------------------------------------
    DOC_NO_SCHEMA("doc.no-schema", Severity.INFO,
            "File contains no API schema and is not treated as a spec", "CLAUDE.md#how-to-make-changes"),
    DOC_SCHEMA_OUTSIDE_SECTION("doc.schema-outside-section", Severity.WARNING,
            "Schema code block is not placed in the '## API Schema' section", "CLAUDE.md#how-to-make-changes"),
    DOC_EMPTY_SCHEMA_SECTION("doc.empty-schema-section", Severity.ERROR,
            "'## API Schema' section contains no code block", "CLAUDE.md#how-to-make-changes"),
    DOC_MULTIPLE_SCHEMA_BLOCKS("doc.multiple-schema-blocks", Severity.WARNING,
            "'## API Schema' section contains more than one code block", "CLAUDE.md#how-to-make-changes"),
    DOC_SECTION_ORDER("doc.section-order", Severity.WARNING,
            "Known sections are not in canonical order", "testing-guideline.md#where-tests-live-the--testing-section"),
    DOC_SECTION_NAME("doc.section-name", Severity.WARNING,
            "Known section uses a non-canonical heading", "testing-guideline.md#where-tests-live-the--testing-section"),
    DOC_MISSING_SECTION("doc.missing-section", Severity.INFO,
            "A section of the spec skeleton is missing", "testing-guideline.md#where-tests-live-the--testing-section"),
    DOC_CLASS_DIAGRAM("doc.class-diagram", Severity.WARNING,
            "The '## Class Diagram' section is missing or does not match the API schema; run 'metalang diagrams'",
            "api-guideline.md#class-diagram"),
    DOC_UNCLOSED_FENCE("doc.unclosed-fence", Severity.ERROR,
            "Fenced code block is never closed", "CLAUDE.md#how-to-make-changes"),
    DOC_TESTS_OUTSIDE_SECTION("doc.tests-outside-section", Severity.WARNING,
            "A 'tests' code block outside the '## Testing' section is ignored", "test-language.md#where-tests-live"),
    DOC_INVALID_ENCODING("doc.invalid-encoding", Severity.ERROR,
            "File is not valid UTF-8 and cannot be read", "CLAUDE.md#audience--language"),

    // --- API documentation -----------------------------------------------------------------------
    DOC_INTERNAL_REFERENCE("doc.internal-reference", Severity.WARNING,
            "API documentation (description or declaration comment) refers to spec internals",
            "api-guideline.md#write-documentation-for-the-users-of-the-api"),
    DOC_DEPRECATED_WITHOUT_REASON("doc.deprecated-without-reason", Severity.WARNING,
            "A @@deprecated element should explain why it is deprecated and name its replacement",
            "api-guideline.md#deprecation"),

    // --- syntax ----------------------------------------------------------------------------------
    SYNTAX_ERROR("syntax.error", Severity.ERROR,
            "Text does not match the meta-language grammar", "api-guideline.md#syntax"),
    SYNTAX_NESTING_TOO_DEEP("syntax.nesting-too-deep", Severity.ERROR,
            "Brackets are nested deeper than the tooling supports", "api-guideline.md#syntax"),
    SYNTAX_TYPE_KEYWORD("syntax.type-keyword", Severity.WARNING,
            "Complex type declared with the non-standard 'type' keyword", "api-guideline.md#complex-types"),
    SYNTAX_USE_SITE_BOUND("syntax.use-site-bound", Severity.ERROR,
            "Bound on a generic argument at the use site; bounds belong to the declaration",
            "api-guideline.md#generic-methods"),
    SYNTAX_TRAILING_RETURN_TYPE("syntax.trailing-return-type", Severity.WARNING,
            "Method declared as 'name(...): Type' instead of 'Type name(...)'", "api-guideline.md#methods"),
    SYNTAX_MISSING_RETURN_TYPE("syntax.missing-return-type", Severity.WARNING,
            "Method declared without return type; use 'void'", "api-guideline.md#methods"),
    SYNTAX_ANNOTATION_IN_COMMENT("syntax.annotation-in-comment", Severity.WARNING,
            "Annotation written inside a comment is ignored by tooling", "api-guideline.md#method-annotations"),

    // --- namespace-level functions ---------------------------------------------------------------
    FUNCTION_NOT_STATIC("function.not-static", Severity.ERROR,
            "Namespace-level functions must be annotated with @@static", "api-guideline.md#namespace-level-functions"),

    // --- naming ----------------------------------------------------------------------------------
    NAMING_NAMESPACE("naming.namespace", Severity.ERROR,
            "Namespace segments must be lowerCamelCase", "api-guideline.md#naming-conventions"),
    NAMING_TYPE("naming.type", Severity.ERROR,
            "Type names must be PascalCase", "api-guideline.md#naming-conventions"),
    NAMING_MEMBER("naming.member", Severity.ERROR,
            "Field, method and parameter names must be lowerCamelCase", "api-guideline.md#naming-conventions"),
    NAMING_ENUM_VALUE("naming.enum-value", Severity.ERROR,
            "Enum values must be UPPER_SNAKE_CASE", "api-guideline.md#naming-conventions"),
    NAMING_CONSTANT("naming.constant", Severity.ERROR,
            "Constant names must be UPPER_SNAKE_CASE", "api-guideline.md#naming-conventions"),
    NAMING_ERROR_ID("naming.error-id", Severity.ERROR,
            "Error identifiers in @@throws must be lowercase-kebab-case", "api-guideline.md#naming-conventions"),
    NAMING_RESERVED("naming.reserved", Severity.ERROR,
            "Attribute and method names must not be reserved names", "api-guideline.md#reserved-names"),
    NAMING_GENERIC("naming.generic", Severity.WARNING,
            "Generic parameter names should be PascalCase after the '$$' prefix",
            "api-guideline.md#generic-type-parameters"),

    // --- namespaces & requires -------------------------------------------------------------------
    NAMESPACE_DUPLICATE_DECLARATION("namespace.duplicate-declaration", Severity.ERROR,
            "Two declarations with the same name in one namespace", "api-guideline.md#namespace"),
    NAMESPACE_SPLIT("namespace.split", Severity.INFO,
            "Namespace is declared in more than one spec file", "api-guideline.md#namespace"),
    REQUIRES_UNKNOWN_NAMESPACE("requires.unknown-namespace", Severity.ERROR,
            "Required namespace does not exist", "api-guideline.md#namespace"),
    REQUIRES_UNKNOWN_TYPE("requires.unknown-type", Severity.ERROR,
            "Required type does not exist in the given namespace", "api-guideline.md#namespace"),
    REQUIRES_UNUSED("requires.unused", Severity.WARNING,
            "Imported type is never used", "api-guideline.md#namespace"),
    REQUIRES_DUPLICATE_NAMESPACE("requires.duplicate-namespace", Severity.WARNING,
            "More than one requires statement for the same namespace", "api-guideline.md#namespace"),
    REQUIRES_SELF("requires.self", Severity.WARNING,
            "Namespace requires types from itself", "api-guideline.md#namespace"),

    // --- type references -------------------------------------------------------------------------
    TYPE_UNKNOWN("type.unknown", Severity.ERROR,
            "Referenced type does not exist", "api-guideline.md#basic-data-types"),
    TYPE_NOT_IMPORTED("type.not-imported", Severity.ERROR,
            "Referenced type exists in another namespace but is not imported", "api-guideline.md#namespace"),
    TYPE_AMBIGUOUS("type.ambiguous", Severity.ERROR,
            "Simple type name is ambiguous; qualify it with its namespace",
            "api-guideline.md#referencing-imported-types"),
    TYPE_UNNECESSARY_QUALIFICATION("type.unnecessary-qualification", Severity.INFO,
            "Qualified type reference where the simple name is unambiguous",
            "api-guideline.md#referencing-imported-types"),
    TYPE_ARITY("type.arity", Severity.ERROR,
            "Wrong number of type arguments", "api-guideline.md#generic-type-parameters"),
    TYPE_INT_WIDTH("type.int-width", Severity.ERROR,
            "Integer width must satisfy 8 <= X <= 256", "api-guideline.md#basic-data-types"),
    TYPE_ANY_STANDALONE("type.any-standalone", Severity.WARNING,
            "ANY used as a standalone type", "api-guideline.md#avoid-any-as-a-standalone-type"),
    TYPE_STREAM_RESULT_OUTSIDE_STREAMING("type.stream-result-outside-streaming", Severity.WARNING,
            "streamResult<T> used outside the return type of a @@streaming method", "api-guideline.md#streaming"),
    GENERIC_UNDECLARED("generic.undeclared", Severity.ERROR,
            "Generic parameter is declared neither by the enclosing type nor by the method",
            "api-guideline.md#generic-methods"),
    GENERIC_DUPLICATE("generic.duplicate", Severity.ERROR,
            "Generic parameter declared twice or shadowing a parameter of the enclosing type",
            "api-guideline.md#generic-methods"),
    GENERIC_BOUND_VIOLATION("generic.bound-violation", Severity.ERROR,
            "Type argument does not satisfy the bound of the type parameter", "api-guideline.md#generic-type-parameters"),
    GENERIC_METHOD_NOT_FINAL("generic.method-not-final", Severity.ERROR,
            "Generic instance method must be @@finalMethod", "api-guideline.md#generic-methods"),
    FINAL_METHOD_OVERRIDDEN("method.final-overridden", Severity.ERROR,
            "Subtype re-declares an inherited @@finalMethod method", "api-guideline.md#method-annotations"),
    FINAL_METHOD_MULTIPLE_INHERITANCE("method.final-multiple-inheritance", Severity.ERROR,
            "@@finalMethod methods inherited from two unrelated abstractions (needs multiple class inheritance)",
            "api-guideline.md#method-annotations"),
    FINAL_METHOD_REDUNDANT("method.final-redundant", Severity.WARNING,
            "@@finalMethod on a @@static method or in a @@finalType has no effect", "api-guideline.md#method-annotations"),

    // --- annotations -----------------------------------------------------------------------------
    ANNOTATION_UNKNOWN("annotation.unknown", Severity.ERROR,
            "Annotation is not defined by the meta-language", "api-guideline.md#attribute-annotations"),
    ANNOTATION_TARGET("annotation.target", Severity.ERROR,
            "Annotation is not allowed on this kind of element", "api-guideline.md#attribute-annotations"),
    ANNOTATION_ARGUMENTS("annotation.arguments", Severity.ERROR,
            "Annotation has invalid arguments", "api-guideline.md#attribute-annotations"),
    ANNOTATION_EMPTY_PARENTHESES("annotation.empty-parentheses", Severity.WARNING,
            "Annotation without arguments written with empty parentheses; write '@@name' instead of '@@name()'",
            "api-guideline.md#annotation-syntax"),
    ANNOTATION_DUPLICATE("annotation.duplicate", Severity.WARNING,
            "Annotation repeated on the same element", "api-guideline.md#attribute-annotations"),
    ANNOTATION_VALUE_TYPE("annotation.value-type", Severity.ERROR,
            "Validation annotation does not fit the element's type", "api-guideline.md#attribute-annotations"),
    ANNOTATION_REDUNDANT_THREAD_SAFE("annotation.redundant-thread-safe", Severity.WARNING,
            "Method of a @@threadSafe type carries its own @@threadSafe", "api-guideline.md#thread-safety-on-types"),
    ANNOTATION_CONTRADICTORY_BOUNDS("annotation.contradictory-bounds", Severity.ERROR,
            "Lower bound annotation is greater than the upper bound (e.g. @@min(10) @@max(1))",
            "api-guideline.md#attribute-annotations"),
    VALUE_CONSTRAINT_VIOLATION("value.constraint-violation", Severity.ERROR,
            "@@default value or enum argument violates the element's validation annotations",
            "api-guideline.md#attribute-annotations"),
    DEFAULT_VALUE_TYPE("default.value-type", Severity.WARNING,
            "@@default value does not match the field type", "api-guideline.md#attribute-annotations"),
    CONSTANT_VALUE_TYPE("constant.value-type", Severity.WARNING,
            "Constant value does not match the declared type", "api-guideline.md#constants"),

    // --- @@oneOf / @@oneOrNoneOf ---------------------------------------------------------------------
    ONEOF_UNKNOWN_FIELD("oneof.unknown-field", Severity.ERROR,
            "@@oneOf/@@oneOrNoneOf references a field that the type does not have",
            "api-guideline.md#complex-type-annotations"),
    ONEOF_NOT_NULLABLE("oneof.not-nullable", Severity.ERROR,
            "All fields listed in @@oneOf/@@oneOrNoneOf must be @@nullable", "api-guideline.md#complex-type-annotations"),
    ONEOF_MIXED_IMMUTABILITY("oneof.mixed-immutability", Severity.ERROR,
            "None or all fields listed in @@oneOf/@@oneOrNoneOf must be @@immutable",
            "api-guideline.md#complex-type-annotations"),
    ONEOF_MULTIPLE_DEFAULTS("oneof.multiple-defaults", Severity.ERROR,
            "At most one field listed in @@oneOf/@@oneOrNoneOf may have a @@default",
            "api-guideline.md#complex-type-annotations"),

    // --- inheritance -----------------------------------------------------------------------------
    EXTENDS_INVALID("extends.invalid", Severity.ERROR,
            "Only complex types (and abstractions) can be extended", "api-guideline.md#abstraction--inheritance"),
    EXTENDS_CYCLE("extends.cycle", Severity.ERROR,
            "Inheritance cycle", "api-guideline.md#abstraction--inheritance"),
    EXTENDS_MULTIPLE("extends.multiple", Severity.INFO,
            "Multiple inheritance is supported but should be avoided", "api-guideline.md#abstraction--inheritance"),
    SEALED_NOT_ABSTRACTION("sealed.not-abstraction", Severity.ERROR,
            "@@sealed is only allowed on an abstraction", "api-guideline.md#abstraction--inheritance"),
    SEALED_UNKNOWN_SUBTYPE("sealed.unknown-subtype", Severity.ERROR,
            "Type listed in @@sealed cannot be resolved", "api-guideline.md#abstraction--inheritance"),
    SEALED_SUBTYPE_NOT_EXTENDING("sealed.subtype-not-extending", Severity.ERROR,
            "Type listed in @@sealed does not extend the sealed abstraction",
            "api-guideline.md#abstraction--inheritance"),
    SEALED_UNLISTED_SUBTYPE("sealed.unlisted-subtype", Severity.ERROR,
            "Type extends a sealed abstraction without being listed in @@sealed",
            "api-guideline.md#abstraction--inheritance"),
    FINAL_TYPE_EXTENDED("final.extended", Severity.ERROR,
            "Type extends a @@finalType", "api-guideline.md#complex-type-annotations"),
    FINAL_TYPE_ON_ABSTRACTION("final.on-abstraction", Severity.ERROR,
            "@@finalType on an abstraction", "api-guideline.md#complex-type-annotations"),
    OVERRIDE_NO_PARENT_FIELD("override.no-parent-field", Severity.ERROR,
            "@@override on a field that no parent type declares", "api-guideline.md#narrowing-inherited-nullability"),
    OVERRIDE_TYPE_MISMATCH("override.type-mismatch", Severity.ERROR,
            "@@override field must keep the parent's type", "api-guideline.md#narrowing-inherited-nullability"),
    OVERRIDE_IMMUTABILITY_MISMATCH("override.immutability-mismatch", Severity.ERROR,
            "@@override field must keep the parent's @@immutable discipline",
            "api-guideline.md#narrowing-inherited-nullability"),
    OVERRIDE_NOT_NARROWING("override.not-narrowing", Severity.ERROR,
            "@@override must narrow a @@nullable parent field to non-nullable",
            "api-guideline.md#narrowing-inherited-nullability"),
    OVERRIDE_MISSING("override.missing", Severity.ERROR,
            "Field re-declares an inherited field without @@override",
            "api-guideline.md#narrowing-inherited-nullability"),

    // --- members ---------------------------------------------------------------------------------
    MEMBER_DUPLICATE_FIELD("member.duplicate-field", Severity.ERROR,
            "Field declared twice", "api-guideline.md#attributes"),
    MEMBER_DUPLICATE_METHOD("member.duplicate-method", Severity.ERROR,
            "Method with the same signature declared twice", "api-guideline.md#methods"),
    MEMBER_DUPLICATE_PARAMETER("member.duplicate-parameter", Severity.ERROR,
            "Parameter declared twice", "api-guideline.md#methods"),
    VARARGS_NOT_LAST("varargs.not-last", Severity.ERROR,
            "Varargs parameter must be the last parameter", "api-guideline.md#variable-arguments-varargs"),
    VARARGS_MULTIPLE("varargs.multiple", Severity.ERROR,
            "A method can have at most one varargs parameter", "api-guideline.md#variable-arguments-varargs"),
    VARARGS_NULLABLE("varargs.nullable", Severity.ERROR,
            "A varargs parameter must not be @@nullable", "api-guideline.md#variable-arguments-varargs"),
    METHOD_ASYNC_AND_STREAMING("method.async-and-streaming", Severity.ERROR,
            "@@async and @@streaming are mutually exclusive", "api-guideline.md#streaming-annotation-combinations"),
    METHOD_STREAMING_STATIC("method.streaming-static", Severity.ERROR,
            "@@streaming must not be combined with @@static", "api-guideline.md#streaming-annotation-combinations"),
    COLLECTION_NULLABLE("collection.nullable", Severity.ERROR,
            "list/set/map must never be @@nullable",
            "api-guideline.md#never-define-nullable-collections, docs/adr/0010-collections-are-never-nullable.md"),
    COLLECTION_NULLABLE_WRAPPER("collection.nullable-wrapper", Severity.WARNING,
            "@@nullable reference to a type whose only content is a collection",
            "api-guideline.md#never-define-nullable-collections, docs/adr/0010-collections-are-never-nullable.md"),
    FIELD_MUTABLE("field.mutable", Severity.INFO,
            "Field is mutable; prefer @@immutable unless mutability is required",
            "api-guideline.md#prefer-immutable-fields-and-objects"),

    // --- default instances -----------------------------------------------------------------------
    INSTANCE_INVALID("instance.invalid", Severity.ERROR,
            "Default instance cannot be resolved (unknown type, function, attribute or argument, wrong type, duplicate "
                    + "or foreign type)", "api-guideline.md#default-instances"),
    INSTANCE_CYCLE("instance.cycle", Severity.ERROR,
            "Default instances depend on each other in a cycle", "api-guideline.md#default-instances"),
    INSTANCE_MISSING("instance.missing", Severity.WARNING,
            "No way to obtain an instance of a type through the API: tests that need one cannot be generated",
            "api-guideline.md#default-instances"),

    // --- tests ------------------------------------------------------------------------------------
    TEST_INVALID("test.invalid", Severity.ERROR,
            "A test does not resolve (unknown function, method, attribute, variable or argument, wrong type, "
                    + "misplaced or unknown annotation)", "test-language.md#validation"),
    TEST_DUPLICATE_ID("test.duplicate-id", Severity.ERROR,
            "Two tests of one namespace have the same id", "test-language.md#tests"),
    TEST_DUPLICATE_NAME("test.duplicate-name", Severity.ERROR,
            "A variable is bound twice in a test", "test-language.md#statements"),
    TEST_UNDECLARED_ERROR("test.undeclared-error", Severity.ERROR,
            "@@expectThrows names an error that no call of the statement declares", "test-language.md#errors"),
    TEST_NULLABLE("test.nullable", Severity.ERROR,
            "A value that may be null is used where null is not allowed", "test-language.md#null"),
    TEST_INCOMPARABLE("test.incomparable", Severity.ERROR,
            "'==' or '!=' on values of incompatible types", "test-language.md#equality"),
    TEST_OUT_OF_RANGE("test.out-of-range", Severity.ERROR,
            "A number does not fit its type", "test-language.md#integers"),
    TEST_AMBIGUOUS_CALL("test.ambiguous-call", Severity.ERROR,
            "An unqualified call fits a built-in function and a function of the spec's namespaces",
            "test-language.md#built-in-functions"),
    TEST_EMPTY("test.empty", Severity.WARNING,
            "A test checks nothing: no assertion and no @@expectThrows", "test-language.md#validation"),
    TEST_DUPLICATE_VALUES("test.duplicate-values", Severity.ERROR,
            "Two named test values of a spec have the same name", "test-language.md#named-test-values"),
    TEST_UNUSED_VALUES("test.unused-values", Severity.WARNING,
            "Named test values are used by no test of their spec", "test-language.md#named-test-values"),

    // --- behavior rules --------------------------------------------------------------------------
    RULE_INVALID_ID("rule.invalid-id", Severity.ERROR,
            "The id of a behavior rule is not lowercase words of letters and digits joined by hyphens",
            "api-guideline.md#behavior-rules"),
    RULE_DUPLICATE_ID("rule.duplicate-id", Severity.ERROR,
            "Two behavior rules of one namespace have the same id", "api-guideline.md#behavior-rules"),
    RULE_OUTSIDE_DESCRIPTION("rule.outside-description", Severity.WARNING,
            "A behavior rule marker outside the '## Description' section is ignored", "api-guideline.md#behavior-rules"),
    RULE_UNKNOWN("rule.unknown", Severity.ERROR,
            "@@rule references a behavior rule that no spec defines", "test-language.md#tests"),

    // --- enums -----------------------------------------------------------------------------------
    ENUM_BODY_ATTRIBUTE("enum.body-attribute", Severity.ERROR,
            "Enum attributes must be declared in the attribute list after the enum name, not in the body",
            "api-guideline.md#enumerations"),
    ENUM_INHERITED_ATTRIBUTE_MISSING("enum.inherited-attribute-missing", Severity.ERROR,
            "Attribute inherited from an abstraction is missing in the enum's attribute list",
            "api-guideline.md#enumerations"),
    ENUM_ATTRIBUTE_TYPE_MISMATCH("enum.attribute-type-mismatch", Severity.ERROR,
            "Enum attribute has a different type than the inherited attribute", "api-guideline.md#enumerations"),
    ENUM_ATTRIBUTE_INVALID("enum.attribute-invalid", Severity.ERROR,
            "Enum attribute declared twice or as varargs", "api-guideline.md#enumerations"),
    ENUM_ARGUMENT_COUNT("enum.argument-count", Severity.ERROR,
            "Enum value does not pass exactly one argument per attribute", "api-guideline.md#enumerations"),
    ENUM_ARGUMENT_TYPE("enum.argument-type", Severity.ERROR,
            "Enum value argument does not match the attribute type", "api-guideline.md#enumerations"),
    ENUM_DUPLICATE_VALUE("enum.duplicate-value", Severity.ERROR,
            "Enum value declared twice", "api-guideline.md#enumerations"),
    ENUM_EMPTY("enum.empty", Severity.WARNING,
            "Enum declares no values", "api-guideline.md#enumerations"),
    ENUM_EXPLICIT_VALUES_METHOD("enum.explicit-values-method", Severity.ERROR,
            "Enums provide values() implicitly; it must not be declared", "api-guideline.md#enumerations");

    private final String id;
    private final Severity severity;
    private final String description;
    private final String reference;

    Rule(final String id, final Severity severity, final String description, final String reference) {
        this.id = id;
        this.severity = severity;
        this.description = description;
        this.reference = reference;
    }

    /**
     * Returns the stable rule identifier.
     *
     * @return the id, e.g. {@code naming.type}
     */
    public String id() {
        return id;
    }

    /**
     * Returns the severity of findings of this rule.
     *
     * @return the severity
     */
    public Severity severity() {
        return severity;
    }

    /**
     * Returns a short description of the rule.
     *
     * @return the description
     */
    public String description() {
        return description;
    }

    /**
     * Returns the document section the rule is derived from.
     *
     * @return reference such as {@code api-guideline.md#streaming}
     */
    public String reference() {
        return reference;
    }

    /**
     * Looks up a rule by its id.
     *
     * @param id the rule id
     * @return the rule, if known
     */
    public static Optional<Rule> byId(final String id) {
        Objects.requireNonNull(id, "id must not be null");
        return Arrays.stream(values()).filter(r -> r.id.equals(id)).findFirst();
    }
}
