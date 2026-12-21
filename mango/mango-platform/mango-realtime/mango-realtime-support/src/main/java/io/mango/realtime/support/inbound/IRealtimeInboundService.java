package io.mango.realtime.support.inbound;

import io.mango.common.contract.LocalCapabilityContract;
import io.mango.realtime.api.dto.RealtimeInboundMessage;

@LocalCapabilityContract
public interface IRealtimeInboundService {

    void dispatch(RealtimeInboundMessage message);

    boolean hasListeners();
}
