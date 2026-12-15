# Documents

Everything here is written for the people working on the V3 specifications and their tooling; the API documentation
for SDK users comes from the specs themselves.

| Where | What belongs there |
|---|---|
| [`adr/`](adr) | Architecture decision records: one decision each, never deleted |
| [`missing-features.md`](missing-features.md) | What the V3 specs do not cover yet - the feature backlog |
| [`TODO.md`](TODO.md) | Open follow-up tasks on the guides, the meta-language, the tooling and the specs |
| [`proposals/`](proposals) | Drafts of API that is not part of `spec/` yet |
| [`analysis/`](analysis) | Measurements and analyses that are input for open decisions or still cited by specs |
| [`runbooks/`](runbooks) | How things work today and how to build, run and verify them |
| [`archive/`](archive) | Documents whose topic is decided, implemented or superseded; kept as background, not updated |

When a document's topic is decided or implemented, move it to `archive/` and add a line under its title that says by
what.

Everything here except the ADRs may be moved, archived or deleted at any time. Therefore an ADR references only
other ADRs and spec files, and a spec references documents of `docs/` other than ADRs only in its
`## Questions & Comments`.

## Contents

- **proposals/**
  - [`custom-fees-analysis.md`](proposals/custom-fees-analysis.md) - token custom fees (HIP-18)
  - [`hooks-analysis.md`](proposals/hooks-analysis.md) - hooks (HIP-1195), deferred
- **analysis/**
  - [`mirror-node-query-conditions.md`](analysis/mirror-node-query-conditions.md) - how the mirror node evaluates query
    conditions, with the probe results for mainnet and testnet and the report to the mirror node team
  - [`sdk-unit-test-analysis.md`](analysis/sdk-unit-test-analysis.md) - unit tests of the V2 SDKs as candidates for spec
    tests
  - [`tck-local-checks.md`](analysis/tck-local-checks.md) - TCK failures caused by checks of the SDK itself (decision open)
- **runbooks/**
  - [`rebuilding-the-spike.md`](runbooks/rebuilding-the-spike.md) - the Java implementation `sdk-java/impl`
  - [`tck-binding.md`](runbooks/tck-binding.md) - the generated TCK servers
  - [`pipeline.html`](runbooks/pipeline.html) - how generator, protobuf tree and TCK server fit together (open in a
    browser)
- **archive/**
  - [`nullable-collections.md`](archive/nullable-collections.md), [`oneof-collections.md`](archive/oneof-collections.md),
    [`oneof-collections-in-code.md`](archive/oneof-collections-in-code.md) - background of ADR-0010 and ADR-0011
  - [`spec-defined-tests.md`](archive/spec-defined-tests.md) - the analysis behind the test language
  - [`size-annotations-audit.md`](archive/size-annotations-audit.md) - the audit behind `@@configuredByNetwork`
  - [`TCK.md`](archive/TCK.md), [`tck-ideas.md`](archive/tck-ideas.md) - earlier TCK approaches
  - [`test-comparison-v2.md`](archive/test-comparison-v2.md) - test comparison V3 vs. V2, as of 2026-12-03
