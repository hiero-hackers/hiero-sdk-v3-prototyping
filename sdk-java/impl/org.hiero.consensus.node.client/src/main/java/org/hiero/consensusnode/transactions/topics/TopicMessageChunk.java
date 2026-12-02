package org.hiero.consensusnode.transactions.topics;

import org.hiero.ledger.TransactionId;
import org.jspecify.annotations.Nullable;

/// The part of a message that one TopicMessageSubmitTransaction carries when the message is submitted in several
/// transactions.
///
/// @param number the number of this chunk, from 1 to total
/// @param total the number of chunks of the message
/// @param initialTransactionId The id of the transaction of the first chunk. Unset for the first chunk: its own id is used when it is packed.
///   Every further chunk sets it.
public record TopicMessageChunk(int number, int total, @Nullable TransactionId initialTransactionId) {

    /// Creates a new `TopicMessageChunk`.
    ///
    /// @throws IllegalArgumentException if a value violates its constraints
    public TopicMessageChunk {
        if (number < 1) {
            throw new IllegalArgumentException("number must be at least 1");
        }
        if (total < 1) {
            throw new IllegalArgumentException("total must be at least 1");
        }
    }
}
