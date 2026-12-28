package io.mango.realtime.api;

import io.mango.common.contract.LocalCapabilityContract;
import io.mango.realtime.api.dto.RealtimeOutboundMessage;

/**
 * Reverse outbound contract used by realtime instances to deliver messages to the node holding local sessions.
 */
@LocalCapabilityContract
public interface RealtimeOutboundApi {

    void dispatch(RealtimeOutboundMessage message);
}
