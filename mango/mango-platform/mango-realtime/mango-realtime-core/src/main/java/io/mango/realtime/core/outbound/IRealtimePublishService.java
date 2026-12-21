package io.mango.realtime.core.outbound;

import io.mango.realtime.api.dto.RealtimeOutboundMessage;

public interface IRealtimePublishService {

    void publish(RealtimeOutboundMessage realtimeOutboundMessage);

    void publishLocal(RealtimeOutboundMessage realtimeOutboundMessage);
}
