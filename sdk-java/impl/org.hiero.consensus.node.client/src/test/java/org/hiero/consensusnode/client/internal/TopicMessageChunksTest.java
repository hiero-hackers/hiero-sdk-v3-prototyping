package org.hiero.consensusnode.client.internal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.hederahashgraph.api.proto.java.ConsensusSubmitMessageTransactionBody;
import com.hederahashgraph.api.proto.java.TransactionBody;
import java.util.List;
import org.hiero.consensusnode.client.Account;
import org.hiero.consensusnode.transactions.PackedTransaction;
import org.hiero.consensusnode.transactions.topics.TopicMessageChunk;
import org.hiero.consensusnode.transactions.topics.TopicMessageSubmitReceipt;
import org.hiero.consensusnode.transactions.topics.TopicMessageSubmitTransaction;
import org.hiero.keys.ByteImportEncoding;
import org.hiero.keys.KeyAlgorithm;
import org.hiero.keys.KeysFactory;
import org.hiero.ledger.AccountId;
import org.hiero.ledger.Address;
import org.hiero.ledger.TransactionId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/// Tests of the chunk information a packed `TopicMessageSubmitTransaction` carries (rules message-chunks and
/// first-chunk-transaction-id of `transactions-topics.md`). The packed body is read from `signableBodies()`.
@DisplayName("Topic message chunks")
class TopicMessageChunksTest {

    private static final Account PAYER = Account.of(new AccountId(0L, 0L, "", 1001L, null, null),
            KeysFactory.createPrivateKey(KeyAlgorithm.ED25519, ByteImportEncoding.HEX,
                    "d3671a1e98bb22f011c0e4bcf5125590e15d8f21a7017309bb558852039bc75c"));
    private static final AccountId NODE = new AccountId(0L, 0L, "", 3L, null, null);
    private static final Address TOPIC = new Address(0L, 0L, "", 1234L);
    private static final byte[] MESSAGE = {0x04, 0x05, 0x06};

    private static ConsensusSubmitMessageTransactionBody submit(
            final PackedTransaction<TopicMessageSubmitReceipt, TopicMessageSubmitTransaction> packed) throws Exception {
        return TransactionBody.parseFrom(packed.signableBodies().getFirst().bytes()).getConsensusSubmitMessage();
    }

    @Test
    @DisplayName("a message in one transaction is packed with its topic and message and without chunk information")
    @Tag("testId:impl/topic-message-chunks/a-message-in-one-transaction-has-no-chunk-information")
    @Tag("rule:consensusnode.transactions.topics/message-chunks")
    void aMessageInOneTransactionHasNoChunkInformation() throws Exception {
        // when
        final ConsensusSubmitMessageTransactionBody submit = submit(
                new TopicMessageSubmitTransaction(TOPIC, MESSAGE, null).pack(PAYER, List.of(NODE)));

        // then
        assertEquals(1234L, submit.getTopicID().getTopicNum());
        assertArrayEquals(MESSAGE, submit.getMessage().toByteArray());
        assertFalse(submit.hasChunkInfo());
    }

    @Test
    @DisplayName("first-chunk-transaction-id: a first chunk names the id of its own transaction")
    @Tag("testId:impl/topic-message-chunks/a-first-chunk-names-the-id-of-its-own-transaction")
    @Tag("rule:consensusnode.transactions.topics/first-chunk-transaction-id")
    void aFirstChunkNamesTheIdOfItsOwnTransaction() throws Exception {
        // given
        final PackedTransaction<TopicMessageSubmitReceipt, TopicMessageSubmitTransaction> packed =
                new TopicMessageSubmitTransaction(TOPIC, MESSAGE, new TopicMessageChunk(1, 3, null))
                        .pack(PAYER, List.of(NODE));

        // when
        final ConsensusSubmitMessageTransactionBody submit = submit(packed);

        // then
        assertEquals(Protobuf.toProto(packed.transactionId()), submit.getChunkInfo().getInitialTransactionID());
        assertEquals(1, submit.getChunkInfo().getNumber());
        assertEquals(3, submit.getChunkInfo().getTotal());
    }

    @Test
    @DisplayName("message-chunks: a further chunk names the id of the first one")
    @Tag("testId:impl/topic-message-chunks/a-further-chunk-names-the-id-of-the-first-one")
    @Tag("rule:consensusnode.transactions.topics/message-chunks")
    void aFurtherChunkNamesTheIdOfTheFirstOne() throws Exception {
        // given
        final TransactionId first = TransactionId.fromString("0.0.1001@1554158542.000000000");

        // when
        final ConsensusSubmitMessageTransactionBody submit = submit(
                new TopicMessageSubmitTransaction(TOPIC, MESSAGE, new TopicMessageChunk(2, 3, first))
                        .pack(PAYER, List.of(NODE)));

        // then
        assertEquals(Protobuf.toProto(first), submit.getChunkInfo().getInitialTransactionID());
        assertEquals(2, submit.getChunkInfo().getNumber());
        assertEquals(3, submit.getChunkInfo().getTotal());
    }
}
