package io.mango.realtime.core.session;

import io.mango.realtime.api.dto.RealtimeOutboundMessage;

/**
 * Protocol-neutral client connection session.
 */
public interface RealtimeSession {

    String id();

    String protocol();

    String tenantId();

    Long userId();

    default String clientId() {
        return null;
    }

    boolean isOpen();

    void send(RealtimeOutboundMessage envelope);
}
