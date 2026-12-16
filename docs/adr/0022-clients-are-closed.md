# ADR-0022: Every client of a node is closed with `close()`

**Status:** Accepted
**Date:** 2026-12-16

## Context

The SDK has three clients of nodes: `HieroClient` for the consensus nodes, `MirrorNodeClient` for the mirror node REST
API and `BlockNodeClient` for a block node. Each holds resources of the process that it alone can release:

- A `HieroClient` holds, in the Java implementation, a gRPC channel per consensus node and an executor [1]. With
  ADR-0021 it becomes an abstraction whose implementation keeps this state [2].
- A `BlockNodeClient` holds a gRPC channel but has no `close()`; the spec records this as open [3].
- The repositories of the mirror node client hold an HTTP client that is never closed; neither the repositories nor
  `MirrorNodeClient` have a `close()` [4].

None of the three can be closed today, so an application that creates clients for a while — one per test, per tenant,
per configuration change — keeps their channels, connections and threads until the process ends.

## Decision

**`HieroClient`, `MirrorNodeClient` and `BlockNodeClient` each get a method `close()` that releases everything the
client holds.**

- After `close()`, every request through the client fails with the new error `client-closed-error`.
- `close()` of a closed client has no effect.
- Each language maps `close()` to its idiom of releasing a resource (e.g. `AutoCloseable` in Java), so that a client
  can be used in the language's scoped form.

**Rejected alternatives:**

- **No `close()`; the SDK releases on its own** (finalizers, a shutdown hook, idle timeouts). Not portable across the
  target languages, and the release would happen at a time the application does not control.
- **Only `HieroClient` now, the two others later.** The problem and the answer are the same for all three, and the
  error and the language mappings are shared.

## Consequences

### Positive

- An application controls the lifetime of every client and can release it deterministically.
- The three clients behave alike; one error identifies the use of a closed client.

### Negative

- Every application has to close its clients; one that forgets it keeps the resources, as today.
- A client that is shared (e.g. by the services of a framework integration) needs an owner who closes it.
- A new error id and a `close()` per client in every language mapping and in `impl`.

### Follow-ups

- Add `close()` and `client-closed-error` to `client.md`, `mirror-node.md` and `block-node.md`; remove the open
  questions [3] and [4]; describe the mapping in the language guides.
- Decide what happens to requests that are running when `close()` is called (fail, or finish first), and whether the
  enterprise `Session` closes the clients it uses.

---

**References:**

1. `sdk-java/impl/org.hiero.consensus.node.client/src/main/java/org/hiero/consensusnode/client/internal/ClientRuntime.java`
   — the runtime of a client holds `Map<ConsensusNode, ManagedChannel> channels` and an `ExecutorService`.
2. [ADR-0021](0021-client-holds-its-typed-network-setting.md).
3. `spec/block-node-client/block-node.md:400` — open question "The client is never closed".
4. `spec/mirror-node-client/mirror-node.md:134-136` — open question "The HTTP client behind a repository is never
   closed".
