# ADR-0019: The network setting provides the derivation paths of mnemonic keys; the SDK derives nothing

**Status:** Proposed
**Date:** 2026-12-02

## Context

### What a derivation path is

A BIP-39 mnemonic (12 or 24 words) is hashed into a seed [1]. From the seed, BIP-32 (secp256k1) and SLIP-10
(Ed25519) derive a tree of keys; a derivation path such as `m/44'/3030'/0'/0'/5'` selects one key in that tree [2][3].
BIP-44 fixes the structure `m/purpose'/coin_type'/account'/change/index` [4]; the coin type identifies the network and
is registered in SLIP-44 [5]. The same words give different keys for different paths and for different curves, so
software that derives keys from the same words must agree on curve **and** path, or a user who enters their words in
another program sees a different, empty account. SLIP-10 allows only hardened derivation for Ed25519 [3].

### The state of the v2 SDKs (checked 2026-12-02)

Every v2 SDK that derives keys from a mnemonic uses the same two paths with coin type `3030`, which SLIP-44 registers
for "Hedera HBAR" [5]:

| SDK | Ed25519 | ECDSA secp256k1 | Custom path |
| --- | --- | --- | --- |
| Java [6] | `toStandardEd25519PrivateKey`: `44, 3030, 0, 0, index`, every level hardened by `derive` [7] | `toStandardECDSAsecp256k1PrivateKey`: "`m/44'/3030'/0'/0/${index}`" | `toStandardECDSAsecp256k1PrivateKeyCustomDerivationPath` |
| JavaScript [8] | `HEDERA_PATH` "`m/44'/3030'/0'/0'`" + index | `SLIP44_ECDSA_HEDERA_PATH` "`m/44'/3030'/0'/0`"; also `SLIP44_ECDSA_ETH_PATH` "`m/44'/60'/0'/0`" | yes |
| Go [9] | `ToStandardEd25519PrivateKey`: `44, 3030, 0, 0, index` | "`m/44'/3030'/0'/0/${index}`" | `ToStandardECDSAsecp256k1PrivateKeyCustomDerivationPath` |
| C++ [10] | `toStandardEd25519PrivateKey`: `44, 3030, 0, 0, index` | `44'/3030'/0'/0/index` | no |
| Swift [11] | no standard method, only `toPrivateKey` | "`m/44'/3030'/0'/0/{index}`" | no |
| Rust [12] | no standard method; `to_private_key` derives `44, 3030, 0, 0` (hardened [13]), the index by a further `derive` | none | no |
| Python [14] | no mnemonic support | – | – |

The paths agree; the scope does not. Swift's `toPrivateKey(passphrase:)` passes `""` instead of the passphrase to
`PrivateKey.fromMnemonic` [11].

### No HIP defines the paths

A search of all 166 HIPs for "derivation path", "m/44", "3030", "BIP-39/44", "SLIP-10/44", "mnemonic", "seed phrase"
and "HD wallet" found no definition [15]. HIP-323 requires a C SDK to recover keys "from mnemonics" without naming a
path [16]; HIP-631 and HIP-1334 mention HD wallets in passing [17][18]. The paths are a convention of the v2 SDKs.

### V3 targets every Hiero network

V3 is not bound to Hedera: `NetworkSetting` describes any network [19], `HederaNetworkSetting` [20] and
`SoloNetworkSetting` [21] extend it, and external modules register further settings [19]. Coin type `3030` is the one of
Hedera HBAR [5]; another Hiero network has its own coin type or none. A path is therefore a property of the network,
not a constant of the SDK.

### How other client libraries do it (checked 2026-12-02)

- **CosmJS** has a path type `HdPath = readonly Slip10RawIndex[]` (index plus hardened) and per network a function with
  the index as parameter: `makeCosmoshubPath(a)` returns `m/44'/118'/0'/0/a` [22]. The curve is a separate parameter
  of the derivation, `Slip10.derivePath(curve, seed, path)` [23].
- **ethers.js** returns paths as strings: `getIndexedAccountPath(index)` (`m/44'/60'/0'/0/index`, "used by wallets like
  MetaMask") and `getAccountPath(index)` (Ledger pattern), both checking `0 <= index < 2^31` [24].
- **Aptos TS SDK** takes a path string and checks it against one pattern per curve: `APTOS_HARDENED_REGEX` (Ed25519)
  and `APTOS_BIP44_REGEX` (secp256k1) [25].

None of them binds the curve to the path type; where two curves exist, separate functions or patterns keep them apart.

## Decision

**The SDK derives no keys from a mnemonic.** V3 has no `Mnemonic` type and no `toStandard…PrivateKey`. Generating and
checking words, computing the seed and deriving keys (BIP-39, BIP-32, SLIP-10) is left to an external library that the
user chooses — often one the application already has. The derived 32 bytes enter the SDK through the existing
`createPrivateKey(algorithm, rawBytes)` [26]. This is final for V3, the enterprise layer included; migration guides
show the v2 calls with a library per language.

**The network setting provides the paths.** `NetworkSetting` gets:

- `supportsDerivationPaths(): bool` — the name follows the capability query `supportsType` of `keys` [27];
- `ed25519DerivationPath(index)` — `m/44'/{coinType}'/0'/0'/index'`, every level hardened;
- `ecdsaDerivationPath(index)` — `m/44'/{coinType}'/0'/0/index`.

Both path methods return a path type of their own that holds the levels (index plus hardened) and gives both the
string notation and the numbers with the hardened bit, the two forms external libraries take [22][24]. The type does
not carry a `KeyAlgorithm`; the two methods keep the curves apart, as in CosmJS and Aptos. A setting without paths
throws an error from both methods; callers check `supportsDerivationPaths()` first instead of catching it. An index
outside `0 … 2^31 − 1` is invalid (BIP-32 reserves the upper half for hardened indices [2]).

**Defaults per network.** A `NetworkSetting` supports no paths by default, so settings registered by external modules
stay valid. Every `HederaNetworkSetting` (mainnet, testnet) uses coin type `3030` — the paths of the v2 SDKs, so the
same words give the same keys as in v2. `SoloNetworkSetting` supports no paths: Solo is a Hiero network, not a Hedera
one, and has no registered coin type.

**Tests.** The spec tests check the path values (`ed25519DerivationPath(5)` is `m/44'/3030'/0'/0'/5'`). A test vector
of the v2 SDKs (mnemonic → key) goes into the API documentation as an example; no SDK test runs it, since the SDK
derives nothing.

**Rejected alternatives:**

- **Derivation in the SDK, as in v2.** It means maintaining security-critical BIP-39 / BIP-32 / SLIP-10 code in every
  language and shipping its dependencies to users who never use a mnemonic; mnemonics are wallet functionality. The
  v2 SDKs show the cost: seven SDKs, four different scopes and a passphrase bug [11][12][14].
- **Neither derivation nor paths** (Solana web3.js style). Each application would have to know the Hedera paths; one
  that guesses wrong derives keys of other accounts than its v2 wallet. The paths are the only Hedera-specific part
  and cost a few lines of spec.
- **Fixed constants in `hedera`.** They would bind the paths to Hedera and leave no place for the coin type of another
  Hiero network.
- **Only the coin type in the setting.** Every application would assemble the paths itself and could get the
  hardening wrong — the one point where Ed25519 and ECDSA differ.
- **A nullable return value.** Rejected for an explicit `supportsDerivationPaths()` plus an error, so neither null
  checks nor try / catch are needed to test the capability.
- **The `KeyAlgorithm` on the path type.** None of the libraries surveyed does it [22][23][24][25]; two methods carry
  the same information.
- **Solo with the Hedera paths.** Convenient for local wallet tests, but it would declare a Hiero network to be Hedera.

## Consequences

### Positive

- The SDK contains no mnemonic cryptography and no dependency for it; users keep the library they already have.
- The paths of all V3 languages are equal by specification, and equal to those of v2: keys derived with V3 paths match
  v2 accounts.
- Hiero networks other than Hedera can define their own coin type through their setting.

### Negative

- v2 users lose `toStandardEd25519PrivateKey` / `toStandardECDSAsecp256k1PrivateKey` and must add a library and a few
  lines of code; some languages lack a common SLIP-10 library for Ed25519.
- The SDK cannot check that a key was derived with the matching curve and path; a wrong library gives a valid key of
  another account. Only the documentation and the test vector guard against it.
- A wallet tested against Solo cannot take the paths from the Solo setting.
- Recovering accounts of the legacy 22-word phrases is no longer possible with the SDK (whether V3 supports them was
  open; this decision answers it with no).
- `NetworkSetting` gains three methods, and the namespace `ledger.config` a new path type or an import of it.

### Follow-ups

- Spec change: the path type, the three methods and the error in `spec/base/ledger-config.md`, the Hedera values in
  `spec/base/hedera.md`, `false` in `spec/base/solo.md`, tests and the documentation example.
- Migration guide per language: v2 `toStandard…` → external library + path + `createPrivateKey`.
- Verify that the Hedera wallets (HashPack, Exodus, …) derive with the same paths; until then this is an assumption.
- Revisit if a Hiero network registers its own SLIP-44 coin type or if Hedera defines the paths in a HIP.

---

**References** (GitHub sources read on 2026-12-02, branch `main`):

1. BIP-39 — https://github.com/bitcoin/bips/blob/master/bip-0039.mediawiki
2. BIP-32 — https://github.com/bitcoin/bips/blob/master/bip-0032.mediawiki
3. SLIP-10, "For ed25519 and curve25519 only hardened" — https://github.com/satoshilabs/slips/blob/master/slip-0010.md
4. BIP-44 — https://github.com/bitcoin/bips/blob/master/bip-0044.mediawiki
5. SLIP-44, row `3030 | HBAR | Hedera HBAR` (also `60` ETH, `118` ATOM, `637` APTOS) —
   https://github.com/satoshilabs/slips/blob/master/slip-0044.md
6. hiero-sdk-java `Mnemonic.java` (`toStandardEd25519PrivateKey`, `toStandardECDSAsecp256k1PrivateKey`, custom path) —
   https://github.com/hiero-ledger/hiero-sdk-java/blob/main/sdk/src/main/java/com/hedera/hashgraph/sdk/Mnemonic.java
7. hiero-sdk-java `PrivateKeyED25519.derive` ("SLIP-10 child key derivation", hardens internally) —
   https://github.com/hiero-ledger/hiero-sdk-java/blob/main/sdk/src/main/java/com/hedera/hashgraph/sdk/PrivateKeyED25519.java;
   test vectors: `MnemonicTest.toStandardED25519PrivateKey` —
   https://github.com/hiero-ledger/hiero-sdk-java/blob/main/sdk/src/test/java/com/hedera/hashgraph/sdk/MnemonicTest.java
8. hiero-sdk-js `Mnemonic.js` — https://github.com/hiero-ledger/hiero-sdk-js/blob/main/packages/cryptography/src/Mnemonic.js
9. hiero-sdk-go `mnemonic.go` — https://github.com/hiero-ledger/hiero-sdk-go/blob/main/sdk/mnemonic.go
10. hiero-sdk-cpp `MnemonicBIP39.cc` — https://github.com/hiero-ledger/hiero-sdk-cpp/blob/main/src/sdk/main/src/MnemonicBIP39.cc
11. hiero-sdk-swift `Mnemonic.swift` — https://github.com/hiero-ledger/hiero-sdk-swift/blob/main/Sources/Hiero/Mnemonic/Mnemonic.swift
12. hiero-sdk-rust `mnemonic/mod.rs` — https://github.com/hiero-ledger/hiero-sdk-rust/blob/main/src/mnemonic/mod.rs
13. hiero-sdk-rust `private_key/mod.rs` (`from_mnemonic_seed`, `derive` "force hardened") —
    https://github.com/hiero-ledger/hiero-sdk-rust/blob/main/src/key/private_key/mod.rs
14. hiero-sdk-python, repository tree without a mnemonic file — https://github.com/hiero-ledger/hiero-sdk-python
15. hiero-improvement-proposals, full-text search of `HIP/*.md` — https://github.com/hiero-ledger/hiero-improvement-proposals
16. HIP-323 — https://github.com/hiero-ledger/hiero-improvement-proposals/blob/main/HIP/hip-323.md
17. HIP-631 — https://github.com/hiero-ledger/hiero-improvement-proposals/blob/main/HIP/hip-631.md
18. HIP-1334 — https://github.com/hiero-ledger/hiero-improvement-proposals/blob/main/HIP/hip-1334.md
19. `spec/base/ledger-config.md:16-33` (`NetworkSetting`, `registerNetworkSetting`)
20. `spec/base/hedera.md:72` (`HederaNetworkSetting`)
21. `spec/base/solo.md:21` (`SoloNetworkSetting`)
22. CosmJS `makeCosmoshubPath` — https://github.com/cosmos/cosmjs/blob/main/packages/amino/src/paths.ts
23. CosmJS `Slip10`, `HdPath`, `Slip10Curve` — https://github.com/cosmos/cosmjs/blob/main/packages/crypto/src/slip10.ts
24. ethers.js `getAccountPath`, `getIndexedAccountPath` — https://github.com/ethers-io/ethers.js/blob/main/src.ts/wallet/hdwallet.ts
25. Aptos TS SDK `APTOS_HARDENED_REGEX`, `APTOS_BIP44_REGEX` —
    https://github.com/aptos-labs/aptos-ts-sdk/blob/main/packages/ts-sdk/src/core/crypto/hdKey.ts
26. `spec/base/keys.md:161` (`createPrivateKey(algorithm, rawBytes)`)
27. `spec/base/keys.md:199`, `:218` (`supportsType`)
