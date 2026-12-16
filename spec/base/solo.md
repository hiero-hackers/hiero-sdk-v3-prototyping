# Solo API

## Description

Support for local networks created with Solo, the tool to run a Hiero network locally (e.g. for
development and testing). Use `SOLO_IDENTIFIER` to look up the network setting of a Solo network.

`rule:solo-setting` The network setting of `SOLO_IDENTIFIER` is a `SoloNetworkSetting` of the network that
`solo one-shot single deploy` starts: the network with the id `0x03` and the name `local`, the mirror node
`http://127.0.0.1:38081/api/v1` and one consensus node, `127.0.0.1` with the gRPC port 35211 and the node account
`0.0.3`.

`rule:solo-typed-setting` `soloSetting()` returns the network setting of `SOLO_IDENTIFIER`, typed with `HbarUnit`, the
unit of the native token of a Hiero consensus node.

`rule:solo-no-derivation-paths` A `SoloNetworkSetting` supports no derivation paths: Solo runs a Hiero network that
has no coin type of its own, so `supportsDerivationPaths()` returns false and `ed25519DerivationPath` and
`ecdsaDerivationPath` fail with an `unsupported-error`.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class SoloNetworkSetting

    NetworkSetting <|-- SoloNetworkSetting
```

## Design Notes

- **No derivation paths for Solo.** Solo is a Hiero network, not a Hedera one, and has no SLIP-44 coin type; giving it
  the Hedera paths (coin type `3030`) would declare it to be Hedera (ADR-0019). A wallet tested against Solo takes the
  paths from a Hedera setting or builds its own `DerivationPath`.

## API Schema — Abstraction

```
namespace solo
requires {NetworkSetting} from ledger.config
requires {HbarUnit} from hedera

constant SOLO_IDENTIFIER:string = "solo" // identifier for a solo based network created by the one-shot command

SoloNetworkSetting extends NetworkSetting<HbarUnit> {
}

// The network setting of a Solo network: the setting registered for SOLO_IDENTIFIER.
@@static SoloNetworkSetting soloSetting()
```

## Testing

```tests
// Source: this spec (SOLO_IDENTIFIER is "solo" and looks up the network setting of a Solo network); the Go SDK (the
// "localhost" name of ClientForName targets the local Solo network).
@@testId("the-solo-identifier-looks-up-a-solo-network-setting")
test "the Solo identifier looks up a Solo network setting" {
    // when
    let setting = ledger.config.getNetworkSetting(identifier: SOLO_IDENTIFIER)

    // then
    assertEquals(expected: "solo", actual: SOLO_IDENTIFIER)
    assertInstanceOf(expected: SoloNetworkSetting, actual: setting)
}

// Source: this spec (`rule:solo-setting`).
@@testId("the-solo-setting-has-the-local-network-its-mirror-node-and-its-consensus-node")
@@rule("solo-setting")
test "the Solo setting has the local network, its mirror node and its consensus node" {
    // when
    let setting = ledger.config.getNetworkSetting(identifier: SOLO_IDENTIFIER)

    // then
    assertEquals(expected: hex(text: "03"), actual: setting.network.id)
    assertEquals(expected: "local", actual: setting.network.name)
    assertEquals(expected: 1, actual: length(value: setting.getMirrorNodes))
    assertTrue(condition: contains(value: setting.getMirrorNodes,
            element: ledger.MirrorNode{restBaseUrl: "http://127.0.0.1:38081/api/v1"}))
    assertEquals(expected: 1, actual: length(value: setting.getConsensusNodes))
    assertTrue(condition: contains(value: setting.getConsensusNodes, element: ledger.ConsensusNode{
            ip: ledger.IpAddress.fromString(value: "127.0.0.1"), port: 35211,
            account: ledger.AccountId.fromString(value: "0.0.3")}))
}

// Source: this spec (`rule:solo-no-derivation-paths`).
@@testId("the-solo-setting-supports-no-derivation-paths")
@@rule("solo-no-derivation-paths")
test "the Solo setting supports no derivation paths" {
    // given
    let setting = ledger.config.getNetworkSetting(identifier: SOLO_IDENTIFIER)

    // when / then
    assertFalse(condition: setting.supportsDerivationPaths())
    @@expectThrows(unsupported-error)
    setting.ed25519DerivationPath(index: 0)
    @@expectThrows(unsupported-error)
    setting.ecdsaDerivationPath(index: 0)
}
```

## Questions & Comments

- **`solo` imports `HbarUnit` from `hedera`.** `SoloNetworkSetting` is a `NetworkSetting<HbarUnit>`, because the native
  token of a Hiero consensus node is the hbar, but Solo is a Hiero network, not a Hedera one (see the Design Notes).
  Should the hbar units move to a namespace of Hiero (e.g. `nativeToken`), so that `solo` does not depend on `hedera`?
  — open
