package io.mango.authorization.starter.resource;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.mango.authorization.api.command.AppCommand;
import io.mango.authorization.api.vo.AppLoginContextVO;
import io.mango.authorization.api.vo.AppVO;
import io.mango.authorization.core.service.IAuthorizationAppService;
import io.mango.resource.support.ResourceTypes;
import io.mango.resource.api.enums.ResourceFieldType;
import io.mango.resource.support.model.ResourceDeclaration;
import io.mango.resource.support.model.ResourceField;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthAppResourceHandlerTest {

    private final IAuthorizationAppService appService = mock(IAuthorizationAppService.class);
    private final AuthAppResourceHandler handler = new AuthAppResourceHandler(appService, new ObjectMapper());

    @Test
    void upsertSynchronizesLogicalAppAndLoginContextWithoutRuntimeRegistryContract() {
        when(appService.upsertBaseline(any())).thenReturn(1L);

        var result = handler.upsert(resource());

        ArgumentCaptor<AppCommand> captor = ArgumentCaptor.forClass(AppCommand.class);
        verify(appService).upsertBaseline(captor.capture());
        AppCommand command = captor.getValue();
        assertThat(handler.resourceType()).isEqualTo(ResourceTypes.AUTH_APP);
        assertThat(result.getTargetTable()).isEqualTo("authorization_app");
        assertThat(result.getTargetId()).isEqualTo(1L);
        assertThat(command.getAppCode()).isEqualTo("internal-admin");
        assertThat(command.getAppName()).isEqualTo("内部管理后台");
        assertThat(command.getStatus()).isEqualTo(1);
        assertThat(command.getLoginMethods()).isNull();
        assertThat(command.getAccessTokenTtl()).isNull();
        assertThat(command.getRefreshTokenTtl()).isNull();
        assertThat(command.getLoginContexts()).singleElement().satisfies(context -> {
            assertThat(context.getActorType()).isEqualTo("INTERNAL_USER");
            assertThat(context.getDefaultFlag()).isEqualTo(1);
        });
    }

    @Test
    void upsertReadsClientSecurityFieldsFromListAndScalarValues() {
        when(appService.upsertBaseline(any())).thenReturn(1L);
        ResourceDeclaration resource = resource();
        put(resource, "loginMethods", ResourceFieldType.LIST, List.of("PASSWORD", "WECHAT"));
        put(resource, "accessTokenTtl", ResourceFieldType.INT, 120);
        put(resource, "refreshTokenTtl", ResourceFieldType.INT, 1440);

        handler.upsert(resource);

        ArgumentCaptor<AppCommand> captor = ArgumentCaptor.forClass(AppCommand.class);
        verify(appService).upsertBaseline(captor.capture());
        assertThat(captor.getValue().getLoginMethods()).containsExactly("PASSWORD", "WECHAT");
        assertThat(captor.getValue().getAccessTokenTtl()).isEqualTo(120);
        assertThat(captor.getValue().getRefreshTokenTtl()).isEqualTo(1440);
    }

    @Test
    void upsertAcceptsCommaSeparatedLoginMethods() {
        when(appService.upsertBaseline(any())).thenReturn(1L);
        ResourceDeclaration resource = resource();
        put(resource, "loginMethods", ResourceFieldType.STRING, " PASSWORD , WECHAT ");

        handler.upsert(resource);

        ArgumentCaptor<AppCommand> captor = ArgumentCaptor.forClass(AppCommand.class);
        verify(appService).upsertBaseline(captor.capture());
        assertThat(captor.getValue().getLoginMethods()).containsExactly("PASSWORD", "WECHAT");
    }

    @Test
    void upsertFallsBackToExistingValuesWhenFieldsAreAbsent() {
        when(appService.upsertBaseline(any())).thenReturn(1L);
        when(appService.getByAppCode("internal-admin")).thenReturn(existing());

        handler.upsert(resource());

        ArgumentCaptor<AppCommand> captor = ArgumentCaptor.forClass(AppCommand.class);
        verify(appService).upsertBaseline(captor.capture());
        assertThat(captor.getValue().getLoginMethods()).containsExactly("PASSWORD");
        assertThat(captor.getValue().getAccessTokenTtl()).isEqualTo(30);
        assertThat(captor.getValue().getRefreshTokenTtl()).isEqualTo(600);
    }

    @Test
    void disableStopsBothAppAndLoginContexts() {
        when(appService.upsertBaseline(any())).thenReturn(1L);
        when(appService.getByAppCode("internal-admin")).thenReturn(existing());

        var result = handler.disable(resource());

        ArgumentCaptor<AppCommand> captor = ArgumentCaptor.forClass(AppCommand.class);
        verify(appService).upsertBaseline(captor.capture());
        assertThat(captor.getValue().getStatus()).isZero();
        assertThat(captor.getValue().getLoginContexts()).allSatisfy(context -> assertThat(context.getStatus()).isZero());
        assertThat(result.getTargetTable()).isEqualTo("authorization_app");
    }

    private AppVO existing() {
        AppLoginContextVO context = new AppLoginContextVO();
        context.setContextId(9L);
        context.setActorType("INTERNAL_USER");
        context.setDefaultFlag(1);
        context.setStatus(1);
        context.setSort(0);
        AppVO app = new AppVO();
        app.setAppId(1L);
        app.setAppCode("internal-admin");
        app.setAppName("内部管理后台");
        app.setStatus(1);
        app.setSort(1);
        app.setLoginMethods(List.of("PASSWORD"));
        app.setAccessTokenTtl(30);
        app.setRefreshTokenTtl(600);
        app.setLoginContexts(List.of(context));
        return app;
    }

    private ResourceDeclaration resource() {
        ResourceDeclaration resource = new ResourceDeclaration();
        resource.setResourceType(ResourceTypes.AUTH_APP);
        put(resource, "appCode", ResourceFieldType.STRING, "internal-admin");
        put(resource, "appName", ResourceFieldType.STRING, "内部管理后台");
        put(resource, "status", ResourceFieldType.INT, 1);
        put(resource, "loginContexts", ResourceFieldType.LIST, List.of(Map.of(
                "actorType", "INTERNAL_USER",
                "defaultFlag", 1,
                "status", 1,
                "sort", 0)));
        return resource;
    }

    private void put(ResourceDeclaration resource, String name, ResourceFieldType type, Object value) {
        ResourceField field = new ResourceField();
        field.setType(type);
        field.setValue(value);
        resource.putField(name, field);
    }
}
