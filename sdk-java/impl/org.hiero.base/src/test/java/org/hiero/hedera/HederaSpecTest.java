package org.hiero.hedera;

import static org.hiero.sdk.testing.Testing.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import org.hiero.ledger.AccountId;
import org.hiero.ledger.ConsensusNode;
import org.hiero.ledger.IpAddress;
import org.hiero.ledger.MirrorNode;
import org.hiero.ledger.config.ConfigFactory;
import org.hiero.ledger.config.DerivationPath;
import org.hiero.ledger.config.NetworkSetting;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/// Tests of the spec `hedera`, generated from the `tests` blocks of its `## Testing` section.
@DisplayName("hedera")
class HederaSpecTest {

    /// The number of tinybars in one of each unit, and its symbol, as the units of HBAR are defined above.
    private static Map<HbarUnit, Long> TINYBARS_PER_UNIT() {
        return Map.of(HbarUnit.TINYBAR, 1L, HbarUnit.MICROBAR, 100L, HbarUnit.MILLIBAR, 100_000L, HbarUnit.HBAR, 100_000_000L, HbarUnit.KILOBAR, 100_000_000_000L, HbarUnit.MEGABAR, 100_000_000_000_000L, HbarUnit.GIGABAR, 100_000_000_000_000_000L);
    }

    private static Map<HbarUnit, String> SYMBOLS() {
        return Map.of(HbarUnit.TINYBAR, "tℏ", HbarUnit.MICROBAR, "μℏ", HbarUnit.MILLIBAR, "mℏ", HbarUnit.HBAR, "ℏ", HbarUnit.KILOBAR, "kℏ", HbarUnit.MEGABAR, "Mℏ", HbarUnit.GIGABAR, "Gℏ");
    }

    /// The consensus nodes of the Hedera mainnet, IP address to node account, as listed in `rule:hedera-mainnet-setting`.
    private static Map<String, String> MAINNET_NODES() {
        return Map.ofEntries(Map.entry("34.239.82.6", "0.0.3"), Map.entry("35.237.200.180", "0.0.3"), Map.entry("3.130.52.236", "0.0.4"), Map.entry("35.186.191.247", "0.0.4"), Map.entry("3.18.18.254", "0.0.5"), Map.entry("35.192.2.25", "0.0.5"), Map.entry("74.50.117.35", "0.0.5"), Map.entry("23.111.186.250", "0.0.5"), Map.entry("107.155.64.98", "0.0.5"), Map.entry("3.114.54.4", "0.0.7"), Map.entry("35.203.82.240", "0.0.7"), Map.entry("35.236.5.219", "0.0.8"), Map.entry("35.183.66.150", "0.0.8"), Map.entry("35.181.158.250", "0.0.9"), Map.entry("35.197.192.225", "0.0.9"), Map.entry("177.154.62.234", "0.0.10"), Map.entry("3.248.27.48", "0.0.10"), Map.entry("35.242.233.154", "0.0.10"), Map.entry("35.204.86.32", "0.0.12"), Map.entry("35.177.162.180", "0.0.12"), Map.entry("34.215.192.104", "0.0.13"), Map.entry("35.234.132.107", "0.0.13"), Map.entry("52.8.21.141", "0.0.14"), Map.entry("35.236.2.27", "0.0.14"), Map.entry("35.228.11.53", "0.0.15"), Map.entry("3.121.238.26", "0.0.15"), Map.entry("141.94.175.187", "0.0.18"), Map.entry("34.82.78.255", "0.0.20"), Map.entry("52.39.162.216", "0.0.20"), Map.entry("34.76.140.109", "0.0.21"), Map.entry("13.36.123.209", "0.0.21"), Map.entry("52.78.202.34", "0.0.22"), Map.entry("34.64.141.166", "0.0.22"), Map.entry("3.18.91.176", "0.0.23"), Map.entry("35.232.244.145", "0.0.23"), Map.entry("69.167.169.208", "0.0.23"), Map.entry("34.89.103.38", "0.0.24"), Map.entry("18.135.7.211", "0.0.24"), Map.entry("34.93.112.7", "0.0.25"), Map.entry("13.232.240.207", "0.0.25"), Map.entry("35.198.220.75", "0.0.28"), Map.entry("18.139.47.5", "0.0.28"), Map.entry("54.74.60.120", "0.0.29"), Map.entry("34.142.71.129", "0.0.29"), Map.entry("80.85.70.197", "0.0.29"), Map.entry("217.76.57.165", "0.0.31"), Map.entry("3.77.94.254", "0.0.31"), Map.entry("34.107.78.179", "0.0.31"), Map.entry("18.136.65.22", "0.0.33"), Map.entry("34.142.172.228", "0.0.33"), Map.entry("34.16.139.248", "0.0.34"), Map.entry("35.155.212.90", "0.0.34"));
    }

    /// The consensus nodes of the Hedera testnet, IP address to node account, as listed in `rule:hedera-testnet-setting`.
    private static Map<String, String> TESTNET_NODES() {
        return Map.ofEntries(Map.entry("34.94.106.61", "0.0.3"), Map.entry("50.18.132.211", "0.0.3"), Map.entry("3.212.6.13", "0.0.4"), Map.entry("35.237.119.55", "0.0.4"), Map.entry("35.245.27.193", "0.0.5"), Map.entry("52.20.18.86", "0.0.5"), Map.entry("34.83.112.116", "0.0.6"), Map.entry("54.70.192.33", "0.0.6"), Map.entry("34.94.160.4", "0.0.7"), Map.entry("54.176.199.109", "0.0.7"), Map.entry("35.155.49.147", "0.0.8"), Map.entry("34.106.102.218", "0.0.8"), Map.entry("34.133.197.230", "0.0.9"), Map.entry("52.14.252.207", "0.0.9"));
    }

    /// `hedera/every-unit-has-its-symbol-and-its-number-of-tinybars`
    ///
    /// Source: this spec (HbarUnit); the unit tests of the Java, JavaScript, Go, Rust and Swift SDKs.
    @Test
    @DisplayName("every unit has its symbol and its number of tinybars")
    @Tag("testId:hedera/every-unit-has-its-symbol-and-its-number-of-tinybars")
    void everyUnitHasItsSymbolAndItsNumberOfTinybars() {
        for (final HbarUnit unit : keys(TINYBARS_PER_UNIT())) {
            // when / then
            assertEquals(get(TINYBARS_PER_UNIT(), unit), unit.baseUnitFactor(), unit.symbol());
            assertEquals(get(SYMBOLS(), unit), unit.symbol());
        }
    }

    /// `hedera/one-of-each-unit-is-its-number-of-tinybars`
    ///
    /// Source: this spec (toTinybars is toBaseUnits); the Java, JavaScript, Go and Rust SDKs (one of each unit in tinybars).
    @Test
    @DisplayName("one of each unit is its number of tinybars")
    @Tag("testId:hedera/one-of-each-unit-is-its-number-of-tinybars")
    void oneOfEachUnitIsItsNumberOfTinybars() {
        for (final HbarUnit unit : keys(TINYBARS_PER_UNIT())) {
            // given
            final Hbar one = new Hbar(1L, unit);

            // when / then
            assertEquals(get(TINYBARS_PER_UNIT(), unit), one.toTinybars(), unit.symbol());
            assertEquals(get(TINYBARS_PER_UNIT(), unit), one.toBaseUnits(), unit.symbol());
        }
    }

    /// `hedera/an-amount-of-whole-units-converts-to-tinybars-and-back`
    ///
    /// Source: the Java, JavaScript and Go SDKs (an amount is converted to every unit and back without loss).
    @Test
    @DisplayName("an amount of whole units converts to tinybars and back")
    @Tag("testId:hedera/an-amount-of-whole-units-converts-to-tinybars-and-back")
    void anAmountOfWholeUnitsConvertsToTinybarsAndBack() {
        for (final HbarUnit unit : keys(TINYBARS_PER_UNIT())) {
            // given
            final Hbar one = new Hbar(1L, unit);

            // when
            final Hbar tinybars = one.to(HbarUnit.TINYBAR);
            final Hbar back = tinybars.to(unit);

            // then
            assertEquals(new Hbar(get(TINYBARS_PER_UNIT(), unit), HbarUnit.TINYBAR), tinybars);
            assertEquals(one, back);
        }
    }

    /// `hedera/an-amount-converts-between-units-by-their-factors`
    ///
    /// Source: the Java and JavaScript SDKs (conversions between units other than tinybar).
    @Test
    @DisplayName("an amount converts between units by their factors")
    @Tag("testId:hedera/an-amount-converts-between-units-by-their-factors")
    void anAmountConvertsBetweenUnitsByTheirFactors() {
        // given
        final Hbar hbar = defaultHbar();

        // when / then
        assertEquals(new Hbar(1_000L, HbarUnit.MILLIBAR), hbar.to(HbarUnit.MILLIBAR));
        assertEquals(new Hbar(1_000_000L, HbarUnit.MICROBAR), hbar.to(HbarUnit.MICROBAR));
        assertEquals(new Hbar(1L, HbarUnit.KILOBAR), new Hbar(1_000L, HbarUnit.HBAR).to(HbarUnit.KILOBAR));
        assertEquals(new Hbar(1_000_000L, HbarUnit.KILOBAR), new Hbar(1L, HbarUnit.GIGABAR).to(HbarUnit.KILOBAR));
    }

    /// `hedera/a-negative-amount-converts-like-a-positive-one`
    ///
    /// Source: the Java, JavaScript, Go and Python SDKs (a negative amount, as used by the sender of a transfer).
    @Test
    @DisplayName("a negative amount converts like a positive one")
    @Tag("testId:hedera/a-negative-amount-converts-like-a-positive-one")
    void aNegativeAmountConvertsLikeAPositiveOne() {
        // given
        final Hbar debit = new Hbar(-5L, HbarUnit.HBAR);

        // when / then
        assertEquals(-500_000_000L, debit.toTinybars());
        assertEquals(new Hbar(-5_000L, HbarUnit.MILLIBAR), debit.to(HbarUnit.MILLIBAR));
    }

    /// `hedera/zero-is-zero-in-every-unit`
    ///
    /// Source: the Java and Go SDKs (zero HBAR).
    @Test
    @DisplayName("zero is zero in every unit")
    @Tag("testId:hedera/zero-is-zero-in-every-unit")
    void zeroIsZeroInEveryUnit() {
        for (final HbarUnit unit : keys(TINYBARS_PER_UNIT())) {
            // when / then
            assertEquals(0L, new Hbar(0L, unit).toTinybars());
            assertEquals(new Hbar(0L, HbarUnit.TINYBAR), new Hbar(0L, unit).to(HbarUnit.TINYBAR));
        }
    }

    /// `hedera/the-largest-amounts-that-fit-into-int64-tinybars-convert-exactly`
    ///
    /// Source: this spec (amounts are int64 tinybars); the largest whole number of gigabars that fits.
    @Test
    @DisplayName("the largest amounts that fit into int64 tinybars convert exactly")
    @Tag("testId:hedera/the-largest-amounts-that-fit-into-int64-tinybars-convert-exactly")
    void theLargestAmountsThatFitIntoInt64TinybarsConvertExactly() {
        // when / then
        assertEquals(9_200_000_000_000_000_000L, new Hbar(92L, HbarUnit.GIGABAR).toTinybars());
        assertEquals(9_223_372_036_854_775_807L, new Hbar(9_223_372_036_854_775_807L, HbarUnit.TINYBAR).toTinybars());
    }

    /// `hedera/an-amount-keeps-its-amount-and-its-unit`
    ///
    /// Source: this spec (an Hbar is its amount and its unit).
    @Test
    @DisplayName("an amount keeps its amount and its unit")
    @Tag("testId:hedera/an-amount-keeps-its-amount-and-its-unit")
    void anAmountKeepsItsAmountAndItsUnit() {
        // when
        final Hbar hbar = new Hbar(42L, HbarUnit.KILOBAR);

        // then
        assertEquals(42L, hbar.amount());
        assertEquals(HbarUnit.KILOBAR, hbar.unit());
    }

    /// `hedera/amounts-of-the-same-number-of-tinybars-are-equal-whatever-their-units`
    ///
    /// Source: this spec (equals); the Java and JavaScript SDKs (amounts are compared in tinybars).
    @Test
    @DisplayName("amounts of the same number of tinybars are equal whatever their units")
    @Tag("testId:hedera/amounts-of-the-same-number-of-tinybars-are-equal-whatever-their-units")
    void amountsOfTheSameNumberOfTinybarsAreEqualWhateverTheirUnits() {
        for (final HbarUnit unit : keys(TINYBARS_PER_UNIT())) {
            // given
            final Hbar one = new Hbar(1L, unit);
            final Hbar inTinybars = new Hbar(get(TINYBARS_PER_UNIT(), unit), HbarUnit.TINYBAR);

            // when / then
            assertEquals(inTinybars, one, unit.symbol());
            assertEquals(inTinybars.hashCode(), one.hashCode(), unit.symbol());
            assertNotEquals(new Hbar(checked(integer(get(TINYBARS_PER_UNIT(), unit)).add(integer(1L)), "int64").longValueExact(), HbarUnit.TINYBAR), one);
        }

        // when / then: units other than tinybars
        assertEquals(new Hbar(1_000L, HbarUnit.HBAR), new Hbar(1L, HbarUnit.KILOBAR));
        assertNotEquals(new Hbar(-1L, HbarUnit.HBAR), defaultHbar());
    }

    /// `hedera/amounts-beyond-int64-tinybars-are-compared-exactly`
    ///
    /// Source: this spec (equals compares exactly): 100 gigabars and 100,000 megabars are both 10^19 tinybars, more than
    /// an int64 holds.
    @Test
    @DisplayName("amounts beyond int64 tinybars are compared exactly")
    @Tag("testId:hedera/amounts-beyond-int64-tinybars-are-compared-exactly")
    void amountsBeyondInt64TinybarsAreComparedExactly() {
        // given
        final Hbar gigabars = new Hbar(100L, HbarUnit.GIGABAR);

        // when / then
        assertEquals(new Hbar(100_000L, HbarUnit.MEGABAR), gigabars);
        assertEquals(new Hbar(100_000L, HbarUnit.MEGABAR).hashCode(), gigabars.hashCode());
        assertNotEquals(new Hbar(100_001L, HbarUnit.MEGABAR), gigabars);
    }

    /// `hedera/a-conversion-to-a-unit-of-which-the-amount-is-no-whole-number-fails`
    ///
    /// Source: this spec (a conversion never loses a part of the amount).
    @Test
    @DisplayName("a conversion to a unit of which the amount is no whole number fails")
    @Tag("testId:hedera/a-conversion-to-a-unit-of-which-the-amount-is-no-whole-number-fails")
    void aConversionToAUnitOfWhichTheAmountIsNoWholeNumberFails() {
        // when / then
        assertThrows(IllegalArgumentException.class, () -> new Hbar(1L, HbarUnit.TINYBAR).to(HbarUnit.HBAR));
        assertThrows(IllegalArgumentException.class, () -> new Hbar(150L, HbarUnit.HBAR).to(HbarUnit.KILOBAR));
        assertThrows(IllegalArgumentException.class, () -> new Hbar(-1L, HbarUnit.MICROBAR).to(HbarUnit.MILLIBAR));
    }

    /// `hedera/an-amount-that-does-not-fit-into-int64-tinybars-fails-to-convert`
    ///
    /// Source: this spec (amounts are int64 in every unit): 93 gigabars are more tinybars than an int64 holds.
    @Test
    @DisplayName("an amount that does not fit into int64 tinybars fails to convert")
    @Tag("testId:hedera/an-amount-that-does-not-fit-into-int64-tinybars-fails-to-convert")
    void anAmountThatDoesNotFitIntoInt64TinybarsFailsToConvert() {
        // given
        final Hbar tooMuch = new Hbar(93L, HbarUnit.GIGABAR);

        // when / then
        assertThrows(IllegalArgumentException.class, () -> tooMuch.toTinybars());
        assertThrows(IllegalArgumentException.class, () -> tooMuch.toBaseUnits());
        assertThrows(IllegalArgumentException.class, () -> tooMuch.to(HbarUnit.TINYBAR));
        assertThrows(IllegalArgumentException.class, () -> new Hbar(-93L, HbarUnit.GIGABAR).toTinybars());
    }

    /// `hedera/the-mainnet-setting-has-the-hedera-mainnet-its-mirror-node-and-its-consensus-nodes`
    ///
    /// Source: this spec (`rule:hedera-mainnet-setting`).
    @Test
    @DisplayName("the mainnet setting has the Hedera mainnet, its mirror node and its consensus nodes")
    @Tag("testId:hedera/the-mainnet-setting-has-the-hedera-mainnet-its-mirror-node-and-its-consensus-nodes")
    @Tag("rule:hedera/hedera-mainnet-setting")
    void theMainnetSettingHasTheHederaMainnetItsMirrorNodeAndItsConsensusNodes() {
        // when
        final NetworkSetting setting = ConfigFactory.getNetworkSetting(HederaConstants.HEDERA_MAINNET_IDENTIFIER);

        // then
        assertInstanceOf(HederaNetworkSetting.class, setting);
        assertEquals(hex("00"), setting.network().id());
        assertEquals("mainnet", setting.network().name());
        assertEquals(1L, length(setting.getMirrorNodes()));
        assertTrue(contains(setting.getMirrorNodes(), new MirrorNode("https://mainnet-public.mirrornode.hedera.com/api/v1")));
        assertEquals(length(MAINNET_NODES()), length(setting.getConsensusNodes()));
        for (final String ip : keys(MAINNET_NODES())) {
            assertTrue(contains(setting.getConsensusNodes(), new ConsensusNode(IpAddress.fromString(ip), 50211, AccountId.fromString(get(MAINNET_NODES(), ip)))), ip);
        }
    }

    /// `hedera/the-testnet-setting-has-the-hedera-testnet-its-mirror-node-and-its-consensus-nodes`
    ///
    /// Source: this spec (`rule:hedera-testnet-setting`).
    @Test
    @DisplayName("the testnet setting has the Hedera testnet, its mirror node and its consensus nodes")
    @Tag("testId:hedera/the-testnet-setting-has-the-hedera-testnet-its-mirror-node-and-its-consensus-nodes")
    @Tag("rule:hedera/hedera-testnet-setting")
    void theTestnetSettingHasTheHederaTestnetItsMirrorNodeAndItsConsensusNodes() {
        // when
        final NetworkSetting setting = ConfigFactory.getNetworkSetting(HederaConstants.HEDERA_TESTNET_IDENTIFIER);

        // then
        assertInstanceOf(HederaNetworkSetting.class, setting);
        assertEquals(hex("01"), setting.network().id());
        assertEquals("testnet", setting.network().name());
        assertEquals(1L, length(setting.getMirrorNodes()));
        assertTrue(contains(setting.getMirrorNodes(), new MirrorNode("https://testnet.mirrornode.hedera.com/api/v1")));
        assertEquals(length(TESTNET_NODES()), length(setting.getConsensusNodes()));
        for (final String ip : keys(TESTNET_NODES())) {
            assertTrue(contains(setting.getConsensusNodes(), new ConsensusNode(IpAddress.fromString(ip), 50211, AccountId.fromString(get(TESTNET_NODES(), ip)))), ip);
        }
    }

    /// `hedera/the-hedera-settings-provide-the-derivation-paths-with-coin-type-3030`
    ///
    /// Source: this spec (`rule:hedera-derivation-paths`); SLIP-44 (coin type 3030 for Hedera HBAR) and the v2 SDKs (Java
    /// toStandardEd25519PrivateKey and toStandardECDSAsecp256k1PrivateKey, JavaScript HEDERA_PATH and
    /// SLIP44_ECDSA_HEDERA_PATH, Go, C++).
    @Test
    @DisplayName("the Hedera settings provide the derivation paths with coin type 3030")
    @Tag("testId:hedera/the-hedera-settings-provide-the-derivation-paths-with-coin-type-3030")
    @Tag("rule:hedera/hedera-derivation-paths")
    void theHederaSettingsProvideTheDerivationPathsWithCoinType3030() {
        for (final String identifier : List.of(HederaConstants.HEDERA_MAINNET_IDENTIFIER, HederaConstants.HEDERA_TESTNET_IDENTIFIER)) {
            // given
            final NetworkSetting setting = ConfigFactory.getNetworkSetting(identifier);

            // when / then
            assertTrue(setting.supportsDerivationPaths(), identifier);
            assertEquals("m/44'/3030'/0'/0'/0'", setting.ed25519DerivationPath(0).toString());
            assertEquals("m/44'/3030'/0'/0'/5'", setting.ed25519DerivationPath(5).toString());
            assertEquals("m/44'/3030'/0'/0/0", setting.ecdsaDerivationPath(0).toString());
            assertEquals("m/44'/3030'/0'/0/5", setting.ecdsaDerivationPath(5).toString());
        }
    }

    /// `hedera/the-largest-index-gives-the-last-hedera-derivation-path`
    ///
    /// Source: this spec (`rule:hedera-derivation-paths`, the index is at most 2^31 - 1); the Java SDK
    /// (MnemonicTest.toStandardED25519PrivateKey derives m/44'/3030'/0'/0'/2147483647').
    @Test
    @DisplayName("the largest index gives the last Hedera derivation path")
    @Tag("testId:hedera/the-largest-index-gives-the-last-hedera-derivation-path")
    @Tag("rule:hedera/hedera-derivation-paths")
    void theLargestIndexGivesTheLastHederaDerivationPath() {
        // given
        final NetworkSetting setting = ConfigFactory.getNetworkSetting(HederaConstants.HEDERA_MAINNET_IDENTIFIER);

        // when
        final DerivationPath ed25519 = setting.ed25519DerivationPath(2_147_483_647);
        final DerivationPath ecdsa = setting.ecdsaDerivationPath(2_147_483_647);

        // then
        assertEquals("m/44'/3030'/0'/0'/2147483647'", ed25519.toString());
        assertEquals(List.of(2_147_483_692L, 2_147_486_678L, 2_147_483_648L, 2_147_483_648L, 4_294_967_295L), ed25519.toNumbers());
        assertEquals("m/44'/3030'/0'/0/2147483647", ecdsa.toString());
        assertEquals(List.of(2_147_483_692L, 2_147_486_678L, 2_147_483_648L, 0L, 2_147_483_647L), ecdsa.toNumbers());
    }

    /// `hedera/a-negative-index-of-a-hedera-derivation-path-is-rejected`
    ///
    /// Source: this spec (the index of a derivation path is at least 0); the Java SDK (MnemonicTest rejects an index
    /// outside the range of a non-hardened index).
    @Test
    @DisplayName("a negative index of a Hedera derivation path is rejected")
    @Tag("testId:hedera/a-negative-index-of-a-hedera-derivation-path-is-rejected")
    void aNegativeIndexOfAHederaDerivationPathIsRejected() {
        // given
        final NetworkSetting setting = ConfigFactory.getNetworkSetting(HederaConstants.HEDERA_MAINNET_IDENTIFIER);

        // when / then
        assertThrows(IllegalArgumentException.class, () -> setting.ed25519DerivationPath(-1));
        assertThrows(IllegalArgumentException.class, () -> setting.ecdsaDerivationPath(-1));
    }

    private static Hbar defaultHbar() {
        return new Hbar(1L, HbarUnit.HBAR);
    }
}
