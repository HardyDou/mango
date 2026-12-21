package io.mango.realtime.core.outbound;

import io.mango.realtime.api.dto.RealtimeOutboundMessage;

public interface IRealtimeReliablePublishService {

    void publish(RealtimeOutboundMessage message);
}
