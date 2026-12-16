# Configuration API

This section defines the API for configuration.

## Description

The config API provides functions to define and retrieve the configuration of a specific network.

### Derivation paths of keys from a mnemonic

Wallets derive keys from a mnemonic (seed phrase, BIP-39) along a derivation path (BIP-32 for ECDSA secp256k1,
SLIP-10 for Ed25519): the same words give different keys for different paths, so software that derives keys from the
same words must use the same path to reach the same accounts. The SDK itself derives no keys from a mnemonic. Use a
BIP-39 / BIP-32 / SLIP-10 library of your choice to compute the 32 bytes of the key along the path that the network
setting provides, and import them with `createPrivateKey(algorithm, rawBytes)` of the `keys` namespace.

`rule:derivation-path-notation` A `DerivationPath` is written as `m` followed by `/` and the index of each level, in
order, with `'` after the index of a hardened level (`m/44'/3030'/0'/0'/5'`); a path without levels is `m`. The number
of a level is its index, plus 2^31 (`0x80000000`) if the level is hardened.

`rule:derivation-path-structure` A network setting that supports derivation paths has a coin type (the number
registered for the network in SLIP-44). For the index `i` and the coin type `c`, `ed25519DerivationPath` returns
`m/44'/c'/0'/0'/i'` (every level hardened, as SLIP-10 requires for Ed25519) and `ecdsaDerivationPath` returns
`m/44'/c'/0'/0/i` (the last two levels not hardened).

`rule:no-derivation-paths-by-default` A network setting supports no derivation paths unless its type defines them:
`supportsDerivationPaths()` returns false, and `ed25519DerivationPath` and `ecdsaDerivationPath` fail with an
`unsupported-error`. Check `supportsDerivationPaths()` before asking for a path.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class NetworkSetting~Unit~ {
        +network: Network~Unit~
        +getConsensusNodes: set~ConsensusNode~
        +getMirrorNodes: set~MirrorNode~
        +supportsDerivationPaths() bool
        +ed25519DerivationPath(index: int32) DerivationPath
        +ecdsaDerivationPath(index: int32) DerivationPath
    }

    class DerivationPathLevel {
        +index: int32
        +hardened: bool
        +toNumber() uint32
    }

    class DerivationPath {
        +levels: list~DerivationPathLevel~
        +toString() string
        +toNumbers() list~uint32~
    }

    DerivationPath --> DerivationPathLevel : levels
```

## Design Notes

- **No key derivation in the SDK.** Deriving keys from a mnemonic is left to an external library (ADR-0019); the SDK
  only provides the paths, because they are the only network-specific part. There is no `Mnemonic` type and no
  `toStandard…PrivateKey` as in the v2 SDKs.
- **Paths as a property of the network.** The coin type depends on the network, so the paths are methods of
  `NetworkSetting` and not constants of the SDK. `HederaNetworkSetting` defines them with the coin type `3030`
  (`spec/base/hedera.md`), `SoloNetworkSetting` defines none (`spec/base/solo.md`); a setting registered by an
  external module defines them by overriding the three methods.
- **One method per curve, no algorithm on the path.** `DerivationPath` does not carry a `KeyAlgorithm`; the two methods
  keep the curves apart, as CosmJS and the Aptos TypeScript SDK do. A path gives both forms external libraries take:
  the string notation (`toString()`) and the numbers with the hardened bit (`toNumbers()`).
- **Index range.** The index is an `int32` of at least 0, i.e. `0 … 2^31 − 1`; BIP-32 reserves the upper half for
  hardened indices. The v2 Java SDK also accepted an already hardened index for ECDSA (`m/44'/3030'/0'/0/0'`); V3 has
  no method for that path, a caller builds it as a `DerivationPath` of its own.

## API Schema

```
namespace ledger.config
requires {Network, ConsensusNode, MirrorNode} from ledger
requires {NativeTokenUnit} from nativeToken

// The full configuration to connect to a specific network. The type argument is the unit of the native token of the
// network.
NetworkSetting<$$Unit extends NativeTokenUnit> {
 
    @@immutable network: Network<$$Unit>
   
    @@immutable  getConsensusNodes: set<ConsensusNode>

    @@immutable  getMirrorNodes: set<MirrorNode>

    // Returns true if the network defines the derivation paths of keys derived from a mnemonic; false by default.
    bool supportsDerivationPaths()

    // The derivation path of the Ed25519 key with the given index: m/44'/{coin type}'/0'/0'/{index}', every level
    // hardened. Fails if the network defines no derivation paths (see supportsDerivationPaths()).
    @@throws(unsupported-error) DerivationPath ed25519DerivationPath(@@min(0) index: int32)

    // The derivation path of the ECDSA (secp256k1) key with the given index: m/44'/{coin type}'/0'/0/{index}, the last
    // two levels not hardened. Fails if the network defines no derivation paths (see supportsDerivationPaths()).
    @@throws(unsupported-error) DerivationPath ecdsaDerivationPath(@@min(0) index: int32)
}

// One level of a derivation path: an index and whether the key of the level is derived hardened.
@@finalType
DerivationPathLevel {
    @@immutable @@min(0) index: int32 // the index, 0 to 2^31 - 1
    @@immutable hardened: bool        // true if the level is hardened (written with ' in the notation)

    // The number of the level as BIP-32 defines it: the index, plus 2^31 if the level is hardened.
    uint32 toNumber()
}

// A derivation path (BIP-32, SLIP-10) that selects one key in the tree of keys derived from a mnemonic, such as
// m/44'/3030'/0'/0'/5'. Pass it to the library that derives the key, as text or as numbers.
@@finalType
DerivationPath {
    @@immutable levels: list<DerivationPathLevel> // the levels below the master key, in order

    // The path in its usual notation, e.g. "m/44'/3030'/0'/0'/5'"; "m" for a path without levels.
    string toString()

    // The numbers of the levels in order, a hardened level with 2^31 added (see DerivationPathLevel.toNumber()).
    list<uint32> toNumbers()
}

// factory methods of `NetworkSetting` that should be added to the namespace in the best language dependent way

// Registers a network setting under the given identifier.
@@static void registerNetworkSetting(identifier: string, setting: NetworkSetting<ANY>)

// Returns the network setting registered for the given identifier; throws if none exists.
// Network settings can be added as plug and play by external modules
// The unit of the native token is not known for a setting found by its identifier; a namespace of a network can offer
// a typed setting (e.g. hedera.mainnetSetting()).
@@throws(not-found-error) @@static NetworkSetting<ANY> getNetworkSetting(identifier: string)
```

## Default Instances for Testing

```
// The configuration of the Hedera testnet.
instance NetworkSetting<ANY> = NetworkSetting<hedera.HbarUnit>{network: DEFAULT, getConsensusNodes: [DEFAULT], getMirrorNodes: [DEFAULT]}

// A hardened level, the first one of every path of `rule:derivation-path-structure`.
instance DerivationPathLevel = DerivationPathLevel{index: 44, hardened: true}

// The path m/44'/3030'/0'/0/5: the ECDSA path of the index 5 with the coin type 3030.
instance DerivationPath = DerivationPath{levels: [
        DerivationPathLevel{index: 44, hardened: true},
        DerivationPathLevel{index: 3030, hardened: true},
        DerivationPathLevel{index: 0, hardened: true},
        DerivationPathLevel{index: 0, hardened: false},
        DerivationPathLevel{index: 5, hardened: false}]}
```

## Examples

The following example shows how to load the network configuration for the Hedera testnet:

```
NetworkSetting<?> setting = NetworkSetting.getNetworkSetting(HEDERA_TESTNET_IDENTIFIER)
HederaNetworkSetting typed = Hedera.testnetSetting();   // the same setting, typed with HbarUnit
```

The following example derives the first Ed25519 key of a mnemonic for the network of a setting. The SDK provides the
path; `seedFromMnemonic` and `deriveSlip10Ed25519` stand for the functions of a BIP-39 / SLIP-10 library:

```
if (setting.supportsDerivationPaths()) {
    DerivationPath path = setting.ed25519DerivationPath(0)        // m/44'/3030'/0'/0'/0' on Hedera
    bytes seed = seedFromMnemonic(words, passphrase)              // external library
    bytes rawKey = deriveSlip10Ed25519(seed, path.toString())     // external library, or path.toNumbers()
    PrivateKey key = createPrivateKey(KeyAlgorithm.ED25519, rawKey)
}
```

## Testing

Tests of the registry of network settings, written as given / when / then. The comment above each test names its
source. The registry is shared by the whole process, so a test registers its settings under an identifier of its own.

```tests
// Source: this spec (getNetworkSetting returns the setting registered for the identifier); the Java and Go SDKs (a
// client is created for the network of a name: Client.forName, ClientForName).
@@testId("a-registered-network-setting-is-returned-for-its-identifier")
test "a registered network setting is returned for its identifier" {
    // given
    let setting = DEFAULT(NetworkSetting)
    registerNetworkSetting(identifier: "ledger-config-test-registered", setting: setting)

    // when
    let found = getNetworkSetting(identifier: "ledger-config-test-registered")

    // then
    assertEquals(expected: setting, actual: found)
}

// Source: this spec (getNetworkSetting throws if no setting exists for the identifier); the Java SDK (Client.forName
// rejects an unknown name).
@@testId("an-identifier-without-a-registered-network-setting-is-rejected")
test "an identifier without a registered network setting is rejected" {
    // when / then
    @@expectThrows(not-found-error)
    getNetworkSetting(identifier: "ledger-config-test-unknown")
}

// Source: this spec (`rule:no-derivation-paths-by-default`).
@@testId("a-network-setting-supports-no-derivation-paths-by-default")
@@rule("no-derivation-paths-by-default")
test "a network setting supports no derivation paths by default" {
    // given
    let setting = DEFAULT(NetworkSetting)

    // when / then
    assertFalse(condition: setting.supportsDerivationPaths())
    @@expectThrows(unsupported-error)
    setting.ed25519DerivationPath(index: 0)
    @@expectThrows(unsupported-error)
    setting.ecdsaDerivationPath(index: 0)
}

// Source: this spec (`rule:derivation-path-notation`); BIP-32 (the notation and the hardened bit 2^31) and the
// derivation paths of the v2 SDKs (Java, JavaScript, Go: m/44'/3030'/0'/0/index for ECDSA).
@@testId("a-derivation-path-is-written-with-its-levels-and-their-hardened-marks")
@@rule("derivation-path-notation")
test "a derivation path is written with its levels and their hardened marks" {
    // given
    let path = DEFAULT(DerivationPath)

    // when / then
    assertEquals(expected: "m/44'/3030'/0'/0/5", actual: path.toString())
    assertEquals(expected: [2_147_483_692, 2_147_486_678, 2_147_483_648, 0, 5], actual: path.toNumbers())
    assertEquals(expected: "m", actual: DerivationPath{levels: []}.toString())
    assertEquals(expected: 0, actual: length(value: DerivationPath{levels: []}.toNumbers()))
}

// Source: this spec (`rule:derivation-path-notation`); BIP-32 (the number of a hardened level is its index plus 2^31,
// at most 2^32 - 1).
@@testId("the-number-of-a-hardened-level-has-the-hardened-bit")
@@rule("derivation-path-notation")
test "the number of a hardened level has the hardened bit" {
    // when / then
    assertEquals(expected: 2_147_483_692, actual: DEFAULT(DerivationPathLevel).toNumber())
    assertEquals(expected: 44, actual: DerivationPathLevel{index: 44, hardened: false}.toNumber())
    assertEquals(expected: 2_147_483_648, actual: DerivationPathLevel{index: 0, hardened: true}.toNumber())
    assertEquals(expected: 4_294_967_295, actual: DerivationPathLevel{index: 2_147_483_647, hardened: true}.toNumber())
    assertEquals(expected: 2_147_483_647, actual: DerivationPathLevel{index: 2_147_483_647, hardened: false}.toNumber())
}

// Source: this spec (the index of a level is at least 0); BIP-32 (indices from 2^31 on are the hardened ones).
@@testId("a-level-with-a-negative-index-is-rejected")
test "a level with a negative index is rejected" {
    // when / then
    @@expectThrows(invalid-argument-error)
    DerivationPathLevel{index: -1, hardened: false}
    @@expectThrows(invalid-argument-error)
    DerivationPathLevel{index: -2_147_483_648, hardened: true}
}
```

## Questions & Comments

- **Registering an identifier twice.** The spec does not say what `registerNetworkSetting` does for an identifier that
  already has a setting: replace it, keep the first one, or fail. Network settings are added "plug and play" by
  external modules, so two modules could claim the same identifier. Should the second registration fail (with a
  declared error), and may the built-in identifiers (`HEDERA_MAINNET_IDENTIFIER`, `SOLO_IDENTIFIER`, ...) be replaced?
- **Reading a derivation path from text.** `DerivationPath` has `toString()` but no `fromString`. A wallet that lets
  its users enter a custom path would need one; the libraries that derive keys usually parse the text themselves.
  Is a parser part of the SDK? — open
