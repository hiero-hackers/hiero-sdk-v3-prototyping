package org.hiero.consensusnode.transactions.topics;

import static org.hiero.sdk.testing.Testing.assertValue;
import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.hiero.authority.Authority;
import org.hiero.authority.PublicKeyAuthority;
import org.hiero.consensusnode.client.Account;
import org.hiero.consensusnode.client.ClientFactory;
import org.hiero.consensusnode.client.HieroClient;
import org.hiero.hedera.Hbar;
import org.hiero.hedera.HbarUnit;
import org.hiero.keys.ByteImportEncoding;
import org.hiero.keys.KeyAlgorithm;
import org.hiero.keys.KeysFactory;
import org.hiero.ledger.AccountId;
import org.hiero.ledger.Address;
import org.hiero.ledger.ConsensusNode;
import org.hiero.ledger.IpAddress;
import org.hiero.ledger.MirrorNode;
import org.hiero.ledger.Network;
import org.hiero.ledger.config.NetworkSetting;
import org.hiero.nativeToken.NativeToken;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/// Tests of `TopicMessageSubmitTransaction`, generated from the specs.
@DisplayName("TopicMessageSubmitTransaction")
class TopicMessageSubmitTransactionTest {

    @Test
    @DisplayName("creates a TopicMessageSubmitTransaction and returns the values")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/create")
    void shouldCreateAndReturnTheValues() {
        final Address topicId = topicIdValue();
        final byte[] message = messageValue();
        final @Nullable TopicMessageChunk chunk = chunkValue();
        final TopicMessageSubmitTransaction subject = new TopicMessageSubmitTransaction(topicId, message, chunk);
        assertValue(topicId, subject.topicId());
        assertValue(message, subject.message());
        assertValue(chunk, subject.chunk());
        assertNull(subject.maxTransactionFee());
        assertNull(subject.validDuration());
        assertNull(subject.memo());
    }

    @Test
    @DisplayName("rejects null for topicId")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/topicId/rejects-null")
    void shouldRejectNullTopicId() {
        assertThrows(NullPointerException.class, () -> new TopicMessageSubmitTransaction((Address) null, messageValue(), chunkValue()));
    }

    @Test
    @DisplayName("rejects null for message")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/message/rejects-null")
    void shouldRejectNullMessage() {
        assertThrows(NullPointerException.class, () -> new TopicMessageSubmitTransaction(topicIdValue(), (byte[]) null, chunkValue()));
    }

    @Test
    @DisplayName("message: accepts the minimum number of elements")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/message/accepts-at-minimum-size")
    void shouldAcceptMessageAtMinimumSize() {
        final byte[] value = new byte[] {1};
        final TopicMessageSubmitTransaction subject = new TopicMessageSubmitTransaction(topicIdValue(), value, chunkValue());
        assertValue(value, subject.message());
    }

    @Test
    @DisplayName("message: rejects fewer elements than the minimum")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/message/rejects-below-minimum-size")
    void shouldRejectMessageBelowMinimumSize() {
        assertThrows(IllegalArgumentException.class, () -> new TopicMessageSubmitTransaction(topicIdValue(), new byte[0], chunkValue()));
    }

    @Test
    @DisplayName("the constructor copies message; the accessor returns a copy")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/message/copies-in")
    void shouldCopyMessageIn() {
        final byte[] value = messageValue();
        final byte[] expected = value.clone();
        final TopicMessageSubmitTransaction subject = new TopicMessageSubmitTransaction(topicIdValue(), value, chunkValue());
        value[0] = (byte) (value[0] + 1);
        assertValue(expected, subject.message());
        final byte[] returned = subject.message();
        assertNotNull(returned);
        returned[0] = (byte) (returned[0] + 1);
        assertValue(expected, subject.message());
    }

    @Test
    @DisplayName("setMaxTransactionFee changes maxTransactionFee and returns the object")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/maxTransactionFee/set")
    void shouldSetMaxTransactionFee() {
        final TopicMessageSubmitTransaction subject = create();
        final @Nullable NativeToken<?, ?> value = maxTransactionFeeOtherValue();
        assertSame(subject, subject.setMaxTransactionFee(value));
        assertValue(value, subject.maxTransactionFee());
    }

    @Test
    @DisplayName("setMaxTransactionFee accepts null")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/maxTransactionFee/set-null")
    void shouldSetMaxTransactionFeeToNull() {
        final TopicMessageSubmitTransaction subject = create();
        subject.setMaxTransactionFee((NativeToken<?, ?>) null);
        assertNull(subject.maxTransactionFee());
    }

    @Test
    @DisplayName("setValidDuration changes validDuration and returns the object")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/validDuration/set")
    void shouldSetValidDuration() {
        final TopicMessageSubmitTransaction subject = create();
        final @Nullable Duration value = validDurationOtherValue();
        assertSame(subject, subject.setValidDuration(value));
        assertValue(value, subject.validDuration());
    }

    @Test
    @DisplayName("setValidDuration accepts null")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/validDuration/set-null")
    void shouldSetValidDurationToNull() {
        final TopicMessageSubmitTransaction subject = create();
        subject.setValidDuration((Duration) null);
        assertNull(subject.validDuration());
    }

    @Test
    @DisplayName("setMemo changes memo and returns the object")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/memo/set")
    void shouldSetMemo() {
        final TopicMessageSubmitTransaction subject = create();
        final @Nullable String value = memoOtherValue();
        assertSame(subject, subject.setMemo(value));
        assertValue(value, subject.memo());
    }

    @Test
    @DisplayName("setMemo accepts null")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/memo/set-null")
    void shouldSetMemoToNull() {
        final TopicMessageSubmitTransaction subject = create();
        subject.setMemo((String) null);
        assertNull(subject.memo());
    }

    @Test
    @DisplayName("setMemo accepts more elements than the maximum")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/memo/set-accepts-at-maximum-bytes")
    void shouldSetMemoAtMaximumBytes() {
        final TopicMessageSubmitTransaction subject = create();
        final @Nullable String value = "ääääääääääääääääääääääääääääääääääääääääääääääääää";
        subject.setMemo(value);
        assertValue(value, subject.memo());
    }

    @Test
    @DisplayName("setMemo rejects more elements than the maximum and keeps the value")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/memo/set-rejects-above-maximum-bytes")
    void shouldNotSetMemoAboveMaximumBytes() {
        final TopicMessageSubmitTransaction subject = create();
        assertThrows(IllegalArgumentException.class, () -> subject.setMemo("ääääääääääääääääääääääääääääääääääääääääääääääääääa"));
        assertValue(null, subject.memo());
    }

    @Test
    @DisplayName("pack(payer, nodes) can be called and returns a value")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/pack/call")
    void shouldCallPack() {
        assertNotNull(create().pack(payerValue(), nodesValue()));
    }

    @Test
    @DisplayName("signWithOperator(client) can be called and returns a value")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/signWithOperator/call")
    void shouldCallSignWithOperator() {
        assertNotNull(create().signWithOperator(clientValue()));
    }

    @Test
    @DisplayName("sign(payer, nodes) can be called and returns a value")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/sign/call")
    void shouldCallSign() {
        assertNotNull(create().sign(payerValue(), nodesValue()));
    }

    @Test
    @DisplayName("signWithOperatorAndSubmit(client) can be called and returns a value")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/signWithOperatorAndSubmit/call")
    void shouldCallSignWithOperatorAndSubmit() {
        assertNotNull(create().signWithOperatorAndSubmit(clientValue()));
    }

    @Test
    @DisplayName("packForBatch(payer, batchKey) can be called and returns a value")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/packForBatch/call")
    void shouldCallPackForBatch() {
        assertNotNull(create().packForBatch(payerValue(), batchKeyValue()));
    }

    @Test
    @DisplayName("signForBatchWithOperator(client, batchKey) can be called and returns a value")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/signForBatchWithOperator/call")
    void shouldCallSignForBatchWithOperator() {
        assertNotNull(create().signForBatchWithOperator(clientValue(), batchKeyValue()));
    }

    @Test
    @DisplayName("signForBatch(payer, batchKey) can be called and returns a value")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitTransaction/signForBatch/call")
    void shouldCallSignForBatch() {
        assertNotNull(create().signForBatch(payerValue(), batchKeyValue()));
    }

    private static Address topicIdValue() {
        return new Address(0L, 0L, "", 1001L);
    }

    private static byte[] messageValue() {
        return new byte[] {1, 2, 3};
    }

    private static TopicMessageChunk chunkValue() {
        return new TopicMessageChunk(1, 1, null);
    }

    private static TopicMessageSubmitTransaction create() {
        return new TopicMessageSubmitTransaction(topicIdValue(), messageValue(), chunkValue());
    }

    private static NativeToken<?, ?> maxTransactionFeeOtherValue() {
        return new Hbar(2L, HbarUnit.TINYBAR);
    }

    private static Duration validDurationOtherValue() {
        return Duration.ofSeconds(2L);
    }

    private static String memoOtherValue() {
        return "value1";
    }

    private static Account payerValue() {
        return Account.of(new AccountId(0L, 0L, "", 1001L, null, null), KeysFactory.createPrivateKey(KeyAlgorithm.ED25519, ByteImportEncoding.HEX, "d3671a1e98bb22f011c0e4bcf5125590e15d8f21a7017309bb558852039bc75c"));
    }

    private static List<AccountId> nodesValue() {
        return List.of(new AccountId(0L, 0L, "", 1001L, null, null));
    }

    private static HieroClient<?> clientValue() {
        return ClientFactory.createClient(new NetworkSetting(new Network<>(new byte[] {(byte) 3}, "local", HbarUnit.HBAR), Set.of(new ConsensusNode(new IpAddress(new byte[] {(byte) 127, (byte) 0, (byte) 0, (byte) 1}), 35211, new AccountId(0L, 0L, "", 3L, null, null))), Set.of(new MirrorNode("http://127.0.0.1:38081"))), Account.of(new AccountId(0L, 0L, "", 1001L, null, null), KeysFactory.createPrivateKey(KeyAlgorithm.ED25519, ByteImportEncoding.HEX, "d3671a1e98bb22f011c0e4bcf5125590e15d8f21a7017309bb558852039bc75c")));
    }

    private static Authority batchKeyValue() {
        return new PublicKeyAuthority(KeysFactory.createPrivateKey(KeyAlgorithm.ED25519, ByteImportEncoding.HEX, "d3671a1e98bb22f011c0e4bcf5125590e15d8f21a7017309bb558852039bc75c").createPublicKey());
    }
}
