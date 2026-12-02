package org.hiero.consensusnode.transactions.topics;

import static org.hiero.sdk.testing.Testing.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.ZonedDateTime;
import java.util.List;
import org.hiero.authority.Authority;
import org.hiero.authority.PublicKeyAuthority;
import org.hiero.consensusnode.client.Account;
import org.hiero.consensusnode.transactions.PackedTransaction;
import org.hiero.keys.ByteImportEncoding;
import org.hiero.keys.KeyAlgorithm;
import org.hiero.keys.KeysFactory;
import org.hiero.keys.PrivateKey;
import org.hiero.keys.PublicKey;
import org.hiero.ledger.AccountId;
import org.hiero.ledger.Address;
import org.hiero.ledger.TransactionId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/// Tests of the spec `transactions-topics`, generated from the `tests` blocks of its `## Testing` section.
@DisplayName("transactions-topics")
class TransactionsTopicsSpecTest {

    /// The expiration time of the topic update tests of the Swift SDK (TopicUpdateTransactionUnitTests:
    /// TestConstants.validStart = Timestamp(seconds: 1_554_158_542, subSecondNanos: 0)) and the Rust SDK
    /// (topic_update_transaction.rs: TEST_EXPIRATION_TIME = VALID_START, 1554158542 seconds), whole seconds.
    private static ZonedDateTime SDK_TEST_EXPIRATION_TIME() {
        return toZonedDateTime("2019-04-01T22:42:22Z");
    }

    /// The message of the topic message submit tests of the Java SDK (TopicMessageSubmitTransactionTest:
    /// testMessageBytes = {0x04, 0x05, 0x06}).
    private static byte[] SDK_TEST_MESSAGE() {
        return hex("040506");
    }

    /// `consensusnode.transactions.topics/a-topic-create-transaction-without-attributes-creates-a-public-immutable-topic`
    ///
    /// Source: this spec (adminAuthority unset: an immutable topic, submitAuthority unset: a public topic); the Python SDK
    /// (test_constructor_default_values of TopicCreateTransaction).
    @Test
    @DisplayName("a topic create transaction without attributes creates a public, immutable topic")
    @Tag("testId:consensusnode.transactions.topics/a-topic-create-transaction-without-attributes-creates-a-public-immutable-topic")
    void aTopicCreateTransactionWithoutAttributesCreatesAPublicImmutableTopic() {
        // when
        final TopicCreateTransaction transaction = new TopicCreateTransaction(null, null, null, null, null);

        // then
        assertNull(transaction.adminAuthority());
        assertNull(transaction.submitAuthority());
        assertNull(transaction.topicMemo());
        assertNull(transaction.autoRenewPeriod());
        assertNull(transaction.autoRenewAccount());
    }

    /// `consensusnode.transactions.topics/a-topic-create-transaction-keeps-its-authorities-memo-auto-renew-period-and-auto-renew-account`
    ///
    /// Source: the Python SDK (test_constructor of TopicCreateTransaction: "Test Topic", an admin and a submit key) and the
    /// Swift SDK (TopicCreateTransactionUnitTests.test_GetSetSubmitKey, test_GetSetAdminKey, test_GetSetAutoRenewAccountId
    /// and test_GetSetAutoRenewPeriod: testAutoRenewPeriod = .days(1) = 86400 seconds).
    @Test
    @DisplayName("a topic create transaction keeps its authorities, memo, auto-renew period and auto-renew account")
    @Tag("testId:consensusnode.transactions.topics/a-topic-create-transaction-keeps-its-authorities-memo-auto-renew-period-and-auto-renew-account")
    void aTopicCreateTransactionKeepsItsAuthoritiesMemoAutoRenewPeriodAndAutoRenewAccount() {
        // given
        final Authority submitAuthority = new PublicKeyAuthority(KeysFactory.createPrivateKey(KeyAlgorithm.ECDSA, ByteImportEncoding.HEX, "8776c6b831a1b61ac10dac0304a2843de4716f54b1919bb91a2685d0fe3f3048").createPublicKey());

        // when
        final TopicCreateTransaction transaction = new TopicCreateTransaction(defaultAuthority(), submitAuthority, "Test Topic", toSeconds(86400L), AccountId.fromString("0.0.5678"));

        // then
        assertEquals(defaultAuthority(), transaction.adminAuthority());
        assertEquals(submitAuthority, transaction.submitAuthority());
        assertEquals("Test Topic", transaction.topicMemo());
        assertEquals(toSeconds(86400L), transaction.autoRenewPeriod());
        assertEquals(AccountId.fromString("0.0.5678"), transaction.autoRenewAccount());
    }

    /// `consensusnode.transactions.topics/a-topic-create-transaction-survives-tobytes-and-frombytes`
    ///
    /// Source: the Java SDK (TopicCreateTransactionTest.shouldBytes and shouldBytesNoSetters; auto-renew period
    /// Duration.ofHours(24) = 86400 seconds) and the Swift SDK (TopicCreateTransactionUnitTests.test_ToFromBytes).
    @Test
    @DisplayName("a topic create transaction survives toBytes and fromBytes")
    @Tag("testId:consensusnode.transactions.topics/a-topic-create-transaction-survives-tobytes-and-frombytes")
    void aTopicCreateTransactionSurvivesToBytesAndFromBytes() {
        // given
        final Account payer = defaultAccount();
        final List<AccountId> nodes = List.of(AccountId.fromString("0.0.3"), AccountId.fromString("0.0.4"));
        final TopicCreateTransaction withAttributes = new TopicCreateTransaction(defaultAuthority(), defaultAuthority(), "Test Topic", toSeconds(86400L), AccountId.fromString("0.0.5678"));
        for (final TopicCreateTransaction transaction : List.of(withAttributes, new TopicCreateTransaction(null, null, null, null, null))) {
            // given
            final PackedTransaction<TopicCreateReceipt, TopicCreateTransaction> packed = transaction.pack(payer, nodes);

            // when
            final PackedTransaction<?, ?> restored = PackedTransaction.fromBytes(packed.toBytes());

            // then
            assertEquals(packed.toBytes(), restored.toBytes());
            assertEquals(packed.signableBodies(), restored.signableBodies());
        }
    }

    /// `consensusnode.transactions.topics/a-topic-update-transaction-changes-nothing-but-what-it-names`
    ///
    /// Source: this spec (every nullable field of an update is "leave unchanged"); the Python SDK
    /// (test_auto_renew_period_omitted_when_unset, test_topic_memo_serialization_distinguishes_unset_and_empty).
    @Test
    @DisplayName("a topic update transaction changes nothing but what it names")
    @Tag("testId:consensusnode.transactions.topics/a-topic-update-transaction-changes-nothing-but-what-it-names")
    void aTopicUpdateTransactionChangesNothingButWhatItNames() {
        // when
        final TopicUpdateTransaction transaction = new TopicUpdateTransaction(defaultAddress(), null, null, null, null, null, null);

        // then
        assertEquals(defaultAddress(), transaction.topicId());
        assertNull(transaction.adminAuthority());
        assertNull(transaction.submitAuthority());
        assertNull(transaction.topicMemo());
        assertNull(transaction.expirationTime());
        assertNull(transaction.autoRenewPeriod());
        assertNull(transaction.autoRenewAccount());
    }

    /// `consensusnode.transactions.topics/a-topic-update-transaction-keeps-its-expiration-time-and-auto-renew-period`
    ///
    /// Source: the Rust SDK (topic_update_transaction.rs get_set_expiration_time and get_set_auto_renew_period:
    /// TEST_EXPIRATION_TIME = VALID_START = 2019-04-01T22:42:22Z, TEST_AUTO_RENEW_PERIOD = Duration::days(1) = 86400
    /// seconds) and the Swift SDK (TopicUpdateTransactionUnitTests: the same values in makeTransaction2).
    @Test
    @DisplayName("a topic update transaction keeps its expiration time and auto-renew period")
    @Tag("testId:consensusnode.transactions.topics/a-topic-update-transaction-keeps-its-expiration-time-and-auto-renew-period")
    void aTopicUpdateTransactionKeepsItsExpirationTimeAndAutoRenewPeriod() {
        // when
        final TopicUpdateTransaction transaction = new TopicUpdateTransaction(defaultAddress(), null, null, null, SDK_TEST_EXPIRATION_TIME(), toSeconds(86400L), null);

        // then
        assertEquals(SDK_TEST_EXPIRATION_TIME(), transaction.expirationTime());
        assertEquals(toSeconds(86400L), transaction.autoRenewPeriod());
    }

    /// `consensusnode.transactions.topics/a-topic-update-transaction-survives-tobytes-and-frombytes`
    ///
    /// Source: the Python SDK (test_topic_update_transaction_with_all_fields: "Comprehensive update", auto-renew account
    /// 0.0.5678), the Java SDK (TopicUpdateTransactionTest.shouldBytes) and the Swift SDK
    /// (TopicUpdateTransactionUnitTests.test_ToFromBytes2: expiration time TestConstants.validStart = 2019-04-01T22:42:22Z,
    /// auto-renew period .days(1) = 86400 seconds).
    @Test
    @DisplayName("a topic update transaction survives toBytes and fromBytes")
    @Tag("testId:consensusnode.transactions.topics/a-topic-update-transaction-survives-tobytes-and-frombytes")
    void aTopicUpdateTransactionSurvivesToBytesAndFromBytes() {
        // given
        final PackedTransaction<TopicUpdateReceipt, TopicUpdateTransaction> packed = new TopicUpdateTransaction(defaultAddress(), defaultAuthority(), defaultAuthority(), "Comprehensive update", SDK_TEST_EXPIRATION_TIME(), toSeconds(86400L), AccountId.fromString("0.0.5678")).pack(defaultAccount(), List.of(AccountId.fromString("0.0.3")));

        // when
        final PackedTransaction<?, ?> restored = PackedTransaction.fromBytes(packed.toBytes());

        // then
        assertEquals(packed.toBytes(), restored.toBytes());
        assertEquals(packed.signableBodies(), restored.signableBodies());
    }

    /// `consensusnode.transactions.topics/a-topic-delete-transaction-keeps-its-topic-and-survives-tobytes-and-frombytes`
    ///
    /// Source: the Java SDK (TopicDeleteTransactionTest.shouldBytes) and the Swift SDK (TopicDeleteTransactionUnitTests
    /// .test_GetSetTopicId and test_ToFromBytes).
    @Test
    @DisplayName("a topic delete transaction keeps its topic and survives toBytes and fromBytes")
    @Tag("testId:consensusnode.transactions.topics/a-topic-delete-transaction-keeps-its-topic-and-survives-tobytes-and-frombytes")
    void aTopicDeleteTransactionKeepsItsTopicAndSurvivesToBytesAndFromBytes() {
        // given
        final TopicDeleteTransaction transaction = new TopicDeleteTransaction(defaultAddress());

        // when
        final PackedTransaction<TopicDeleteReceipt, TopicDeleteTransaction> packed = transaction.pack(defaultAccount(), List.of(AccountId.fromString("0.0.3")));
        final PackedTransaction<?, ?> restored = PackedTransaction.fromBytes(packed.toBytes());

        // then
        assertEquals(defaultAddress(), transaction.topicId());
        assertEquals(packed.signableBodies(), restored.signableBodies());
    }

    /// `consensusnode.transactions.topics/a-topic-message-submit-transaction-keeps-its-topic-and-message-and-has-no-chunk`
    ///
    /// Source: this spec (a message that fits into one transaction has no chunk); the Java SDK
    /// (TopicMessageSubmitTransactionTest.getSetTopicId and getSetMessage: the message {0x04, 0x05, 0x06}).
    @Test
    @DisplayName("a topic message submit transaction keeps its topic and message and has no chunk")
    @Tag("testId:consensusnode.transactions.topics/a-topic-message-submit-transaction-keeps-its-topic-and-message-and-has-no-chunk")
    @Tag("rule:consensusnode.transactions.topics/message-chunks")
    void aTopicMessageSubmitTransactionKeepsItsTopicAndMessageAndHasNoChunk() {
        // when
        final TopicMessageSubmitTransaction transaction = new TopicMessageSubmitTransaction(defaultAddress(), SDK_TEST_MESSAGE(), null);

        // then
        assertEquals(defaultAddress(), transaction.topicId());
        assertEquals(SDK_TEST_MESSAGE(), transaction.message());
        assertNull(transaction.chunk());
    }

    /// `consensusnode.transactions.topics/a-topic-message-submit-transaction-keeps-its-chunk`
    ///
    /// Source: this spec (`rule:message-chunks`: the further chunks name the id of the first one); the mirror node REST
    /// API (chunk_info of a topic message: initial_transaction_id, number, total).
    @Test
    @DisplayName("a topic message submit transaction keeps its chunk")
    @Tag("testId:consensusnode.transactions.topics/a-topic-message-submit-transaction-keeps-its-chunk")
    @Tag("rule:consensusnode.transactions.topics/message-chunks")
    void aTopicMessageSubmitTransactionKeepsItsChunk() {
        // given
        final TransactionId initial = defaultTransactionId();
        final TopicMessageChunk first = new TopicMessageChunk(1, 3, null);
        final TopicMessageChunk second = new TopicMessageChunk(2, 3, initial);

        // when
        final TopicMessageSubmitTransaction transaction = new TopicMessageSubmitTransaction(defaultAddress(), SDK_TEST_MESSAGE(), second);

        // then
        assertEquals(second, transaction.chunk());
        assertEquals(2, second.number());
        assertEquals(3, second.total());
        assertEquals(initial, second.initialTransactionId());
        assertNull(first.initialTransactionId());
    }

    /// `consensusnode.transactions.topics/an-empty-topic-message-is-rejected`
    ///
    /// Source: this spec (`message` is not empty); HAPI (an empty message fails with INVALID_TOPIC_MESSAGE).
    @Test
    @DisplayName("an empty topic message is rejected")
    @Tag("testId:consensusnode.transactions.topics/an-empty-topic-message-is-rejected")
    void anEmptyTopicMessageIsRejected() {
        // when / then
        assertThrows(IllegalArgumentException.class, () -> new TopicMessageSubmitTransaction(defaultAddress(), hex(""), null));
    }

    /// `consensusnode.transactions.topics/a-chunk-numbered-below-1-is-rejected`
    ///
    /// Source: this spec (chunks are numbered from 1); HAPI (INVALID_CHUNK_NUMBER: the number is from 1 to total).
    @Test
    @DisplayName("a chunk numbered below 1 is rejected")
    @Tag("testId:consensusnode.transactions.topics/a-chunk-numbered-below-1-is-rejected")
    void aChunkNumberedBelow1IsRejected() {
        // when / then
        assertThrows(IllegalArgumentException.class, () -> new TopicMessageChunk(0, 1, null));
        assertThrows(IllegalArgumentException.class, () -> new TopicMessageChunk(1, 0, null));
    }

    /// `consensusnode.transactions.topics/a-topic-message-submit-transaction-survives-tobytes-and-frombytes`
    ///
    /// Source: the Java SDK (TopicMessageSubmitTransactionTest.shouldBytesNoSetters and shouldSerialize: the message
    /// {0x04, 0x05, 0x06}); this spec (`rule:first-chunk-transaction-id`: the first chunk is packed with its own id).
    @Test
    @DisplayName("a topic message submit transaction survives toBytes and fromBytes")
    @Tag("testId:consensusnode.transactions.topics/a-topic-message-submit-transaction-survives-tobytes-and-frombytes")
    void aTopicMessageSubmitTransactionSurvivesToBytesAndFromBytes() {
        // given
        final Account payer = defaultAccount();
        final List<AccountId> nodes = List.of(AccountId.fromString("0.0.5005"), AccountId.fromString("0.0.5006"));
        final TopicMessageSubmitTransaction whole = new TopicMessageSubmitTransaction(defaultAddress(), SDK_TEST_MESSAGE(), null);
        final TopicMessageSubmitTransaction firstChunk = new TopicMessageSubmitTransaction(defaultAddress(), SDK_TEST_MESSAGE(), new TopicMessageChunk(1, 2, null));
        final TopicMessageSubmitTransaction secondChunk = new TopicMessageSubmitTransaction(defaultAddress(), SDK_TEST_MESSAGE(), new TopicMessageChunk(2, 2, defaultTransactionId()));
        for (final TopicMessageSubmitTransaction transaction : List.of(whole, firstChunk, secondChunk)) {
            // given
            final PackedTransaction<TopicMessageSubmitReceipt, TopicMessageSubmitTransaction> packed = transaction.pack(payer, nodes);

            // when
            final PackedTransaction<?, ?> restored = PackedTransaction.fromBytes(packed.toBytes());

            // then
            assertEquals(packed.toBytes(), restored.toBytes());
            assertEquals(packed.signableBodies(), restored.signableBodies());
        }
    }

    private static Authority defaultAuthority() {
        return new PublicKeyAuthority(defaultPublicKey());
    }

    private static PublicKey defaultPublicKey() {
        return defaultPrivateKey().createPublicKey();
    }

    private static PrivateKey defaultPrivateKey() {
        return KeysFactory.createPrivateKey(KeyAlgorithm.ED25519, ByteImportEncoding.HEX, "d3671a1e98bb22f011c0e4bcf5125590e15d8f21a7017309bb558852039bc75c");
    }

    private static Account defaultAccount() {
        return Account.of(defaultAccountId(), defaultPrivateKey());
    }

    private static AccountId defaultAccountId() {
        return new AccountId(0L, 0L, "", 1001L, null, null);
    }

    private static Address defaultAddress() {
        return new Address(0L, 0L, "", 1001L);
    }

    private static TransactionId defaultTransactionId() {
        return TransactionId.generateTransactionId(defaultAddress());
    }
}
