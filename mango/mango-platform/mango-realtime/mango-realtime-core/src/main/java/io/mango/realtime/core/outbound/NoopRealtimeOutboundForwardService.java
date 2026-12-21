package io.mango.realtime.core.outbound;

import io.mango.common.contract.LocalCapabilityContract;
import io.mango.realtime.api.dto.RealtimeOutboundMessage;
import io.mango.realtime.core.presence.RealtimePresence;

import java.util.Collection;

@LocalCapabilityContract
public class NoopRealtimeOutboundForwardService implements IRealtimeOutboundForwardService {

    @Override
    public void forward(Collection<RealtimePresence> presences, RealtimeOutboundMessage message) {
    }

    @Override
    public boolean isNoop() {
        return true;
    }
}
