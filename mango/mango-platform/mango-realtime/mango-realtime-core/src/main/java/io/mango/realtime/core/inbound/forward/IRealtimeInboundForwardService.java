package io.mango.realtime.core.inbound.forward;

import io.mango.realtime.api.dto.RealtimeInboundMessage;

public interface IRealtimeInboundForwardService {

    void forward(RealtimeInboundMessage message);
}
