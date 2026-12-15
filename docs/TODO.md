# TODO

Open follow-up tasks for the V3 SDK prototyping effort. See [`CLAUDE.md`](../CLAUDE.md) for project orientation and
[`guidelines/api-guideline.md`](../guidelines/api-guideline.md) for the meta-language.

## Best-practice guides

- [ ] **Document the `$$Self` self-type mapping in `api-best-practices-js.md`.**
  The native-token abstraction uses an F-bounded self-type
  (`NativeToken<$$Self extends NativeToken<$$Self, $$Unit>, $$Unit extends NativeTokenUnit>`, see
  [`spec/base/native-token.md`](../spec/base/native-token.md)) so that `to(...)` returns the concrete type (e.g. `Hbar`)
  instead of the abstraction. The Java, TypeScript, Rust, Go and Python guides describe their mapping; the JavaScript
  guide does not yet. Also consider a dedicated "self type" section in `guidelines/api-guideline.md` so the convention
  is defined once for all languages.

## Build and tooling

- [ ] **Get the protobuf-generated Java classes out of the `com.hedera*` packages — by contributing managed options
  to `protobuf-maven-plugin` upstream.**

  **Why it matters.** Java is the only target language where this is a real problem. Rust puts the messages in
  `hiero_consensus_node_client::proto` (the crate name is the namespace, `mod proto` is not `pub`), TypeScript in a
  non-exported subpath of `@hiero/consensus-node-client`, and Go will land them under
  `github.com/hiero-ledger/hiero-sdk-go/.../internal/proto`. Only Java package names are global to the class path.

  And the collision is not hypothetical:
  [`tooling/protobuf/consensus-node/sdk/transaction_list.proto`](../tooling/protobuf/consensus-node/sdk/transaction_list.proto)
  declares `option java_package = "com.hedera.hashgraph.sdk.proto"` — literally the package of **hiero-sdk-java v2** —
  and the bulk of the tree declares `com.hederahashgraph.api.proto.java`, which v2 also ships. An application that
  depends on both v2 and v3 gets duplicate classes on the class path, and on the module path a **split package**,
  which is a hard JPMS resolution failure rather than a warning.

  **Until it lands we keep the current packages.** They are wrong only for the coexistence case above, and the
  module exports them with a qualified `exports … to …`, so nothing outside the SDK can reach them anyway.

  **Why upstream rather than locally.** `io.github.ascopes:protobuf-maven-plugin` has no equivalent of buf's managed
  mode — all 49 of its parameters, across its three mojos, are about languages, sources, imports, plugins and
  descriptors; none rewrites a file option. But the plugin already owns every building block, so the feature is small:

  | Building block | State in the plugin (3.6.0) |
  |---|---|
  | emit a descriptor set | `outputDescriptorFile`, `outputDescriptorIncludeImports`, `outputDescriptorRetainOptions` |
  | consume a descriptor set | `sourceDescriptorPaths`, `ProtocInvocation.getInputDescriptorFiles()` |
  | parse and mutate one | `protobuf-java` is already a `compile` dependency |
  | tell "generate" from "import" apart | the `sources/FilesToCompile` class |

  `ProtocExecutor` passes `--descriptor_set_in` / `--descriptor_set_out` / `--include_imports` / `--retain_options`
  straight through to protoc; no class in the plugin touches `DescriptorProtos` yet.

  **The mechanism, verified with protoc alone** (buf can do managed mode because it builds the
  `CodeGeneratorRequest` itself; a protoc-invoking plugin cannot — but it can round-trip a descriptor set):

  ```
  protoc --descriptor_set_out=set.binpb --include_imports …   # 1. compile the sources
  <rewrite java_package in the FileDescriptorSet>             # 2. mutate
  protoc --descriptor_set_in=set.binpb --java_out=… …         # 3. generate
  → org/hiero/sdk/protobuf/com/hederahashgraph/api/proto/java/TokenBalances.java
  ```

  **The one correctness trap, found by getting it wrong first.** Rewriting *every* `java_package` also rewrites the
  well-known types, and the generated code then references `org.hiero.sdk.protobuf.com.google.protobuf.UInt32Value`
  — a class that does not exist at runtime, because the well-known types come from `protobuf-java` under their real
  package. The rule is: **rewrite only the files being generated, never the imported ones.** That is exactly the
  distinction `FilesToCompile` already models.

  **Sketch of the contribution:**
  1. a configuration bean, e.g. `<managedOptions><javaPackagePrefix>…</javaPackagePrefix></managedOptions>`;
  2. a branch in `ProtobufBuildOrchestrator.createProtocInvocation`: with managed options set, one protoc call
     becomes the three-step chain above;
  3. a transform of ~50 lines — `FileDescriptorSet.parseFrom`, set `options.javaPackage` for each file in
     `FilesToCompile`, write it back;
  4. an invoker IT (`maven-invoker-plugin` is already a dependency).

  **Two design questions for the maintainer** ([ascopes/protobuf-maven-plugin](https://github.com/ascopes/protobuf-maven-plugin)):
  - *Prefix semantics.* buf replaces `java_package` with `<prefix>.<proto package>`; the simpler rule is
    `<prefix>.<existing java_package>`. buf's gives shorter names (`org.hiero.sdk.protobuf.proto` for the 134 files
    that declare `package proto`) but changes more.
  - *Interaction with `outputDescriptorFile`*: should the emitted descriptor carry the managed options or the
    originals?

  **When it lands here:** set the option in
  [`sdk-java/protobuf/pom.xml`](../sdk-java/protobuf/pom.xml), update the three `exports` of its `module-info.java`,
  rewrite the imports in the four spike files that use protobuf classes (`AccountCreateTransaction`,
  `ClientRuntime`, `DefaultPackedTransaction`, `Protobuf` — all of them import from
  `com.hederahashgraph.api.proto.java` only, so it is one prefix) and change the value of
  `java.externalNamespace.consensusnode.proto` in [`sdk-java/generator.properties`](../sdk-java/generator.properties)
  to the new package.

- **`externalNamespace` for TypeScript, Rust and Go.** [ADR-0009](adr/0009-protobuf-messages-in-the-spi.md) maps the
  namespace `consensusnode.proto` to the generated protobuf code instead of generating empty placeholders beside it.
  Only the Java generator implements the key; the other three still generate the placeholders, which makes their
  `TransactionSupport` as unimplementable as the Java one was.

  Rust is straightforward (`rust.externalNamespace.consensusnode.proto = crate::proto`, plus `pub mod proto` instead
  of `mod proto`). **TypeScript needs one more step:** the four messages live in four different modules
  (`transaction_pb.ts`, `transaction_response_pb.ts`, `transaction_receipt_pb.ts`, `transaction_record_pb.ts`) and
  the module is not derivable from the message name, so the key has to point at a small hand-written re-export
  module and `internal/proto` has to appear in the package's `exports` map. Go has no protobuf wiring at all yet.

## Enterprise layer

- [ ] **Staking options for `AccountCreateParams` and `ContractCreateParams`.** The enterprise services have no staking
  options; a staked account or contract is created with `AccountCreateTransaction` / `ContractCreateTransaction` of
  the consensus node client, whose `@@oneOrNoneOf(stakedAccountId, stakedNodeId)` mirrors HAPI's `oneof staked_id`.
  The enterprise layer avoids `@@oneOf`-style rules. If staking is needed there, one option is a shared value type
  instead of two exclusive fields, e.g. `@@nullable staking: StakingTarget` with
  `@@sealed(StakedToAccount, StakedToNode) abstraction StakingTarget` (`StakedToAccount{accountId}`,
  `StakedToNode{nodeId}`) and `declineStakingReward` beside it, used by both parameter types.

## Test language

- [ ] **Varargs in tests.** A varargs parameter takes only a single value in a `tests` block, not a list of values
  (found while porting V2 unit tests into the specs). Decide how a test passes several values and add it to
  [`guidelines/test-language.md`](../guidelines/test-language.md).
