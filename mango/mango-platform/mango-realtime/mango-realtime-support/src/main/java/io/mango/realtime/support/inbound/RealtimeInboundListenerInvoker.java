package io.mango.realtime.support.inbound;

import io.mango.realtime.api.dto.RealtimeInboundMessage;

public interface RealtimeInboundListenerInvoker {

    String[] types();

    int order();

    String description();

    void invoke(RealtimeInboundMessage message);
}
