package io.mango.authorization.starter.controller;

import io.mango.authorization.api.query.ApiResourceManualQuery;
import io.mango.authorization.api.query.ApiResourcePageQuery;
import io.mango.authorization.core.service.IApiResourceService;
import io.mango.authorization.core.service.IApiResourcePermissionService;
import io.mango.common.exception.BizException;
import io.mango.common.result.CommonCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class ApiResourceAdminControllerGuardTest {

    @Test
    @DisplayName("四个端点都先经过权限校验，校验失败时不落到服务层")
    void everyEndpointChecksPermissionFirst() {
        IApiResourceService service = mock(IApiResourceService.class);
        IApiResourcePermissionService guard = mock(IApiResourcePermissionService.class);
        BizException denied = new BizException(CommonCode.FORBIDDEN.getCode(), "权限不足");
        doThrow(denied).when(guard).requireListPermission();
        doThrow(denied).when(guard).requireManualPermission();
        ApiResourceAdminController controller = new ApiResourceAdminController(service, guard);

        assertDenied(denied, () -> controller.pageApiResources(new ApiResourcePageQuery()));
        assertDenied(denied, controller::listApiResourceFilterOptions);
        assertDenied(denied, () -> controller.saveManualApiResource(null));
        assertDenied(denied, () -> controller.releaseManualApiResource(new ApiResourceManualQuery()));

        verify(service, never()).pageApiResources(any());
        verify(service, never()).listApiResourceFilterOptions();
        verify(service, never()).saveManualApiResource(any());
        verify(service, never()).releaseManualApiResource(any());
    }

    private static void assertDenied(BizException expected, org.junit.jupiter.api.function.Executable call) {
        BizException thrown = assertThrows(BizException.class, call);
        assertEquals(expected.getCode(), thrown.getCode());
    }
}
