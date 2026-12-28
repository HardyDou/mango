package io.mango.realtime.core.inbound.forward;

import io.mango.realtime.api.dto.RealtimeInboundMessage;

@FunctionalInterface
public interface RealtimeInboundTargetAuthorizer {

    boolean canPublish(RealtimeInboundMessage message);
}
