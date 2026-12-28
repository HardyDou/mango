package io.mango.platform.event.core.event;

import io.mango.common.vo.PageResult;
import io.mango.system.api.event.command.ReconsumeSystemEventCommand;
import io.mango.system.api.event.query.SystemEventPageQuery;
import io.mango.system.api.event.vo.SystemEventVO;

/**
 * 系统事件运维内部服务。
 */
public interface ISystemEventService {

    PageResult<SystemEventVO> page(SystemEventPageQuery query);

    SystemEventVO detail(String messageId);

    boolean reconsume(ReconsumeSystemEventCommand command);
}
