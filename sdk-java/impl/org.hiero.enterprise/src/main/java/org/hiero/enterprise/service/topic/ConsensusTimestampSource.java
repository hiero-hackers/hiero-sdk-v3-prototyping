package org.hiero.enterprise.service.topic;


/// Where submitMessage takes the consensus timestamp of a submitted message from; a receipt does not carry it.
public enum ConsensusTimestampSource {

    /// the last chunk as the mirror node has it: free, but submitMessage waits until the mirror node has it
    MIRROR_NODE,
    /// the record of the last chunk from the consensus node: available at once, but a paid query
    RECORD;
}
