package io.mango.realtime.core.outbound;

import io.mango.common.contract.LocalCapabilityContract;
import io.mango.realtime.api.dto.RealtimeOutboundMessage;
import io.mango.realtime.core.presence.RealtimePresence;

import java.util.Collection;

@LocalCapabilityContract
public interface IRealtimeOutboundForwardService {

    void forward(Collection<RealtimePresence> presences, RealtimeOutboundMessage message);

    default boolean isNoop() {
        return false;
    }
}
