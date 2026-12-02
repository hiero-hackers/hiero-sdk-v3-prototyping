/// `TopicService` works with consensus topics (the Consensus Service): creating and deleting topics, submitting messages
/// and reading them. Messages can be read page by page with `getMessages`, fetched by sequence number, or received live
/// with `subscribe`, which keeps delivering new messages as they reach consensus. A topic without a submit authority is
/// public, so anyone may submit messages to it; a topic with an admin authority can be updated or deleted later.
///
/// The service works with whole messages: a message that was submitted in several chunks is one `TopicMessage`, both
/// when it is submitted and when it is read. To work with the single chunks, use the mirror node client
/// (`mirrornode.topic`).
///
/// ### Large messages
///
/// A consensus node accepts a limited number of message bytes per transaction, so `submitMessage` submits a longer
/// message in several transactions (chunks). The limit is set per network; `TopicServiceConfig.maxChunkBytes` tells the
/// service how many bytes one transaction may carry. Its default of 1024 bytes is the limit of a Hiero consensus node
/// unless the network changes it.
///
/// `rule:message-chunk-size` `submitMessage` submits a message of at most `maxChunkBytes` bytes in one transaction
/// without chunk information. A longer message is cut into chunks of `maxChunkBytes` bytes in order, the last one with
/// the rest, and each chunk is submitted in a transaction of its own, numbered from 1 and linked to the first one as
/// `TopicMessageSubmitTransaction` describes for chunks. The operator of the session pays for every chunk.
///
/// `rule:message-chunks-in-order` The chunks are submitted one after the other: a chunk is submitted only when the one
/// before it has reached consensus successfully. The first chunk that fails stops `submitMessage` with a `service-error`;
/// the chunks submitted before it stay in the topic, since a message on a topic cannot be removed.
///
/// `rule:submitted-message` `submitMessage` returns the `TopicMessage` of the whole message: the topic, the operator of
/// the session as payer, the message as it was passed, and the sequence number and the consensus timestamp of the last
/// chunk, the moment the whole message has reached consensus. A receipt carries no consensus timestamp, so the service
/// takes it from where
/// `TopicServiceConfig.consensusTimestampSource` says: from the mirror node (free, but the service waits until the mirror
/// node has the last chunk) or from the record of the last chunk (available at once, but a paid query).
///
/// `rule:whole-messages-are-read` `getMessages`, `getMessageBySequenceNumber` and `subscribe` put the chunks of a message
/// together (the chunks with the same initial transaction id, in the order of their numbers) and return one
/// `TopicMessage` per message, with the sequence number and the consensus timestamp of its last chunk. A message is
/// complete when all its chunks are present; an incomplete message is never returned. `getMessages` returns a message
/// on the page that holds its last chunk. `getMessageBySequenceNumber` returns `null` unless the sequence number is that
/// of a message in one transaction or of the last chunk of a complete message. `subscribe` delivers a message as soon as
/// its last chunk has reached consensus; a message in one transaction is delivered as soon as it is there.
package org.hiero.enterprise.service.topic;
