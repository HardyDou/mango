package io.mango.realtime.starter.outbox;

import io.mango.realtime.api.dto.RealtimeOutboundMessage;

public record RealtimeOutboxPayload(RealtimeOutboundMessage message) {
}
