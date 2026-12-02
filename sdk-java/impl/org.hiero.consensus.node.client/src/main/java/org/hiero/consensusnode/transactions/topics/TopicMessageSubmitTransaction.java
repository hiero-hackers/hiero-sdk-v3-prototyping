package org.hiero.consensusnode.transactions.topics;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletionStage;
import org.hiero.authority.Authority;
import org.hiero.consensusnode.client.Account;
import org.hiero.consensusnode.client.HieroClient;
import org.hiero.consensusnode.client.internal.Packing;
import org.hiero.consensusnode.client.internal.TopicKinds;
import org.hiero.consensusnode.transactions.PackedTransaction;
import org.hiero.consensusnode.transactions.Response;
import org.hiero.consensusnode.transactions.Transaction;
import org.hiero.ledger.AccountId;
import org.hiero.ledger.Address;
import org.hiero.nativeToken.NativeToken;
import org.jspecify.annotations.Nullable;

/// Submits a message, or one chunk of a message, to a topic. The topic's submitAuthority must sign if it is set. The
/// message must fit into one transaction; a larger message is submitted in several transactions, one chunk each (the
/// enterprise `TopicService` does this automatically).
public final class TopicMessageSubmitTransaction extends Transaction<TopicMessageSubmitReceipt, TopicMessageSubmitTransaction> {

    private final Address topicId;
    private final byte[] message;
    private final @Nullable TopicMessageChunk chunk;

    /// Creates a new `TopicMessageSubmitTransaction`.
    ///
    /// @throws NullPointerException if a required value is `null`
    /// @throws IllegalArgumentException if a value violates its constraints
    public TopicMessageSubmitTransaction(
            final Address topicId,
            final byte[] message,
            final @Nullable TopicMessageChunk chunk) {
        super();
        Objects.requireNonNull(topicId, "topicId must not be null");
        this.topicId = topicId;
        Objects.requireNonNull(message, "message must not be null");
        if (message.length < 1) {
            throw new IllegalArgumentException("message must contain at least 1 element(s)");
        }
        this.message = message.clone();
        this.chunk = chunk;
    }

    /// the topic to submit the message to
    public Address topicId() {
        return topicId;
    }

    /// the message, or the part of it that this chunk carries
    public byte[] message() {
        return message.clone();
    }

    /// which part of a message in several chunks; unset for a message in one transaction
    public @Nullable TopicMessageChunk chunk() {
        return chunk;
    }

    @Override
    public PackedTransaction<TopicMessageSubmitReceipt, TopicMessageSubmitTransaction> pack(final Account payer, final List<AccountId> nodes) {
        return new Packing<>(TopicKinds.TOPIC_MESSAGE_SUBMIT).pack(this, payer, nodes);
    }

    @Override
    public CompletionStage<PackedTransaction<TopicMessageSubmitReceipt, TopicMessageSubmitTransaction>> signWithOperator(final HieroClient<?> client) {
        return new Packing<>(TopicKinds.TOPIC_MESSAGE_SUBMIT).signWithOperator(this, client);
    }

    /// Packs this transaction with the given Account as payer and adds the signatures of its signer.
    @Override
    public CompletionStage<PackedTransaction<TopicMessageSubmitReceipt, TopicMessageSubmitTransaction>> sign(final Account payer, final List<AccountId> nodes) {
        return new Packing<>(TopicKinds.TOPIC_MESSAGE_SUBMIT).sign(this, payer, nodes);
    }

    @Override
    public CompletionStage<Response<TopicMessageSubmitReceipt>> signWithOperatorAndSubmit(final HieroClient<?> client) {
        return new Packing<>(TopicKinds.TOPIC_MESSAGE_SUBMIT).signWithOperatorAndSubmit(this, client);
    }

    /// Packs this transaction as the *inner* transaction of a BatchTransaction (HIP-551), without
    /// signing it. Unlike pack(payer, nodes), this produces a single TransactionBody addressed to no
    /// consensus node (nodeAccountID = 0.0.0) instead of one body per target node — an inner batch
    /// transaction is never submitted to a node on its own; it is embedded into
    /// BatchTransaction.innerTransactions and executed by the network as part of the batch. The
    /// returned PackedTransaction still carries its own TransactionId (payer + validStart); further
    /// signatures use PackedTransaction.sign(...) / signableBodies().
    ///
    /// batchKey names the Authority that must sign the *outer* BatchTransaction for this inner
    /// transaction to execute — the inner author's controlled opt-in to being batched. Whether a
    /// transaction type may be batched at all is decided by the network.
    @Override
    public PackedTransaction<TopicMessageSubmitReceipt, TopicMessageSubmitTransaction> packForBatch(final Account payer, final Authority batchKey) {
        return new Packing<>(TopicKinds.TOPIC_MESSAGE_SUBMIT).packForBatch(this, payer, batchKey);
    }

    /// Packs this transaction for a batch with the client's operator as payer and adds the operator's
    /// signature. The batch counterpart of signWithOperator(client).
    @Override
    public CompletionStage<PackedTransaction<TopicMessageSubmitReceipt, TopicMessageSubmitTransaction>> signForBatchWithOperator(final HieroClient<?> client, final Authority batchKey) {
        return new Packing<>(TopicKinds.TOPIC_MESSAGE_SUBMIT).signForBatchWithOperator(this, client, batchKey);
    }

    /// Packs this transaction for a batch with the given Account as payer and adds the signature of its signer. The
    /// batch counterpart of sign(payer, nodes).
    @Override
    public CompletionStage<PackedTransaction<TopicMessageSubmitReceipt, TopicMessageSubmitTransaction>> signForBatch(final Account payer, final Authority batchKey) {
        return new Packing<>(TopicKinds.TOPIC_MESSAGE_SUBMIT).signForBatch(this, payer, batchKey);
    }

    @Override
    public String toString() {
        return "TopicMessageSubmitTransaction[maxTransactionFee=" + maxTransactionFee()
                + ", validDuration=" + validDuration()
                + ", memo=" + memo()
                + ", topicId=" + topicId()
                + ", message=" + "byte[" + message().length + "]"
                + ", chunk=" + chunk()
                + "]";
    }
}
