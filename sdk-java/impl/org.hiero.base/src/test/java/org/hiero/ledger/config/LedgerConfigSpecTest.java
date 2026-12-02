package org.hiero.ledger.config;

import static org.hiero.sdk.testing.Testing.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import org.hiero.hedera.HbarUnit;
import org.hiero.ledger.AccountId;
import org.hiero.ledger.ConsensusNode;
import org.hiero.ledger.IpAddress;
import org.hiero.ledger.MirrorNode;
import org.hiero.ledger.Network;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/// Tests of the spec `ledger-config`, generated from the `tests` blocks of its `## Testing` section.
@DisplayName("ledger-config")
class LedgerConfigSpecTest {

    /// `ledger.config/a-registered-network-setting-is-returned-for-its-identifier`
    ///
    /// Source: this spec (getNetworkSetting returns the setting registered for the identifier); the Java and Go SDKs (a
    /// client is created for the network of a name: Client.forName, ClientForName).
    @Test
    @DisplayName("a registered network setting is returned for its identifier")
    @Tag("testId:ledger.config/a-registered-network-setting-is-returned-for-its-identifier")
    void aRegisteredNetworkSettingIsReturnedForItsIdentifier() {
        // given
        final NetworkSetting setting = defaultNetworkSetting();
        ConfigFactory.registerNetworkSetting("ledger-config-test-registered", setting);

        // when
        final NetworkSetting found = ConfigFactory.getNetworkSetting("ledger-config-test-registered");

        // then
        assertEquals(setting, found);
    }

    /// `ledger.config/an-identifier-without-a-registered-network-setting-is-rejected`
    ///
    /// Source: this spec (getNetworkSetting throws if no setting exists for the identifier); the Java SDK (Client.forName
    /// rejects an unknown name).
    @Test
    @DisplayName("an identifier without a registered network setting is rejected")
    @Tag("testId:ledger.config/an-identifier-without-a-registered-network-setting-is-rejected")
    void anIdentifierWithoutARegisteredNetworkSettingIsRejected() {
        // when / then
        assertThrows(NoSuchElementException.class, () -> ConfigFactory.getNetworkSetting("ledger-config-test-unknown"));
    }

    /// `ledger.config/a-network-setting-supports-no-derivation-paths-by-default`
    ///
    /// Source: this spec (`rule:no-derivation-paths-by-default`).
    @Test
    @DisplayName("a network setting supports no derivation paths by default")
    @Tag("testId:ledger.config/a-network-setting-supports-no-derivation-paths-by-default")
    @Tag("rule:ledger.config/no-derivation-paths-by-default")
    void aNetworkSettingSupportsNoDerivationPathsByDefault() {
        // given
        final NetworkSetting setting = defaultNetworkSetting();

        // when / then
        assertFalse(setting.supportsDerivationPaths());
        assertThrows(UnsupportedOperationException.class, () -> setting.ed25519DerivationPath(0));
        assertThrows(UnsupportedOperationException.class, () -> setting.ecdsaDerivationPath(0));
    }

    /// `ledger.config/a-derivation-path-is-written-with-its-levels-and-their-hardened-marks`
    ///
    /// Source: this spec (`rule:derivation-path-notation`); BIP-32 (the notation and the hardened bit 2^31) and the
    /// derivation paths of the v2 SDKs (Java, JavaScript, Go: m/44'/3030'/0'/0/index for ECDSA).
    @Test
    @DisplayName("a derivation path is written with its levels and their hardened marks")
    @Tag("testId:ledger.config/a-derivation-path-is-written-with-its-levels-and-their-hardened-marks")
    @Tag("rule:ledger.config/derivation-path-notation")
    void aDerivationPathIsWrittenWithItsLevelsAndTheirHardenedMarks() {
        // given
        final DerivationPath path = defaultDerivationPath();

        // when / then
        assertEquals("m/44'/3030'/0'/0/5", path.toString());
        assertEquals(List.of(2_147_483_692L, 2_147_486_678L, 2_147_483_648L, 0L, 5L), path.toNumbers());
        assertEquals("m", new DerivationPath(List.of()).toString());
        assertEquals(0L, length(new DerivationPath(List.of()).toNumbers()));
    }

    /// `ledger.config/the-number-of-a-hardened-level-has-the-hardened-bit`
    ///
    /// Source: this spec (`rule:derivation-path-notation`); BIP-32 (the number of a hardened level is its index plus 2^31,
    /// at most 2^32 - 1).
    @Test
    @DisplayName("the number of a hardened level has the hardened bit")
    @Tag("testId:ledger.config/the-number-of-a-hardened-level-has-the-hardened-bit")
    @Tag("rule:ledger.config/derivation-path-notation")
    void theNumberOfAHardenedLevelHasTheHardenedBit() {
        // when / then
        assertEquals(2_147_483_692L, defaultDerivationPathLevel().toNumber());
        assertEquals(44L, new DerivationPathLevel(44, false).toNumber());
        assertEquals(2_147_483_648L, new DerivationPathLevel(0, true).toNumber());
        assertEquals(4_294_967_295L, new DerivationPathLevel(2_147_483_647, true).toNumber());
        assertEquals(2_147_483_647L, new DerivationPathLevel(2_147_483_647, false).toNumber());
    }

    /// `ledger.config/a-level-with-a-negative-index-is-rejected`
    ///
    /// Source: this spec (the index of a level is at least 0); BIP-32 (indices from 2^31 on are the hardened ones).
    @Test
    @DisplayName("a level with a negative index is rejected")
    @Tag("testId:ledger.config/a-level-with-a-negative-index-is-rejected")
    void aLevelWithANegativeIndexIsRejected() {
        // when / then
        assertThrows(IllegalArgumentException.class, () -> new DerivationPathLevel(-1, false));
        assertThrows(IllegalArgumentException.class, () -> new DerivationPathLevel(-2_147_483_648, true));
    }

    private static NetworkSetting defaultNetworkSetting() {
        return new NetworkSetting(defaultNetwork(), Set.of(defaultConsensusNode()), Set.of(defaultMirrorNode()));
    }

    private static Network<?> defaultNetwork() {
        return new Network<>(new byte[] {(byte) 3}, "local", HbarUnit.HBAR);
    }

    private static ConsensusNode defaultConsensusNode() {
        return new ConsensusNode(defaultIpAddress(), 35211, new AccountId(0L, 0L, "", 3L, null, null));
    }

    private static IpAddress defaultIpAddress() {
        return new IpAddress(new byte[] {(byte) 127, (byte) 0, (byte) 0, (byte) 1});
    }

    private static MirrorNode defaultMirrorNode() {
        return new MirrorNode("http://127.0.0.1:38081");
    }

    private static DerivationPath defaultDerivationPath() {
        return new DerivationPath(List.of(new DerivationPathLevel(44, true), new DerivationPathLevel(3030, true), new DerivationPathLevel(0, true), new DerivationPathLevel(0, false), new DerivationPathLevel(5, false)));
    }

    private static DerivationPathLevel defaultDerivationPathLevel() {
        return new DerivationPathLevel(44, true);
    }
}
