package io.mango.resource.sync.starter;

import io.mango.common.result.R;
import io.mango.resource.api.ResourceDeclarationApi;
import io.mango.resource.api.command.RegisterResourceDeclarationsCommand;
import io.mango.resource.api.enums.ResourceApplyMode;
import io.mango.resource.support.config.ResourceRegistryProperties;
import io.mango.resource.support.declaration.ResourceDeclarationCollector;
import io.mango.resource.support.model.ResourceDeclaration;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 参与方注册：没有 Bootstrap 写权限的应用只上报自己管理的模块，且不带代际信息。
 */
class ResourceParticipantRegistrarTest {

    private final ResourceRegistryProperties properties = new ResourceRegistryProperties();

    @Test
    void registersOnlyDeclarationsOfServedModulesWithoutAuthority() throws Throwable {
        CapturingApi api = new CapturingApi();
        ResourceParticipantRegistrar registrar = new ResourceParticipantRegistrar(properties,
                collectorWith(declaration("file-preview", "A"), declaration("file", "B")),
                api, new ResourceManifestSerializer(), "mango-file-preview-app", List.of("file-preview"));

        assertThat(registerOnce(registrar)).isTrue();
        assertThat(api.commands).hasSize(1);
        RegisterResourceDeclarationsCommand command = api.commands.getFirst();
        assertThat(command.getAppCode()).isEqualTo("mango-file-preview-app");
        assertThat(command.getModuleCodes()).containsExactly("file-preview");
        assertThat(command.getApplyMode()).isEqualTo(ResourceApplyMode.EXPAND);
        assertThat(command.getEnvironmentKey()).isNull();
        assertThat(command.getGeneration()).isNull();
        assertThat(command.getFencingToken()).isNull();
        assertThat(command.getDeclarations()).contains("\"id\":\"A\"").doesNotContain("\"id\":\"B\"");
    }

    @Test
    void skipsWhenNoServedModulesConfigured() throws Throwable {
        CapturingApi api = new CapturingApi();
        ResourceParticipantRegistrar registrar = new ResourceParticipantRegistrar(properties,
                collectorWith(declaration("file-preview", "A")), api, new ResourceManifestSerializer(),
                "mango-file-preview-app", List.of());

        assertThat(registerOnce(registrar)).isFalse();
        assertThat(api.commands).isEmpty();
    }

    @Test
    void keepsRetryingWhenPlatformRejects() throws Throwable {
        CapturingApi api = new CapturingApi();
        api.fail = true;
        ResourceParticipantRegistrar registrar = new ResourceParticipantRegistrar(properties,
                collectorWith(declaration("file-preview", "A")), api, new ResourceManifestSerializer(),
                "mango-file-preview-app", List.of("file-preview*"));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> registerOnce(registrar))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("rejected");
        assertThat(api.commands).hasSize(1);
    }

    private boolean registerOnce(ResourceParticipantRegistrar registrar) throws Throwable {
        var method = ResourceParticipantRegistrar.class.getDeclaredMethod("register");
        method.setAccessible(true);
        try {
            return (boolean) method.invoke(registrar);
        } catch (java.lang.reflect.InvocationTargetException exception) {
            throw exception.getTargetException();
        }
    }

    private ResourceDeclarationCollector collectorWith(ResourceDeclaration... declarations) {
        ResourceDeclarationCollector collector = mock(ResourceDeclarationCollector.class);
        when(collector.collectBootstrap()).thenReturn(List.of(declarations));
        return collector;
    }

    private ResourceDeclaration declaration(String moduleCode, String id) {
        ResourceDeclaration declaration = new ResourceDeclaration();
        declaration.setId(id);
        declaration.setModuleCode(moduleCode);
        return declaration;
    }

    private static final class CapturingApi implements ResourceDeclarationApi {

        private final List<RegisterResourceDeclarationsCommand> commands = new ArrayList<>();
        private boolean fail;

        @Override
        public R<Boolean> registerDeclarations(RegisterResourceDeclarationsCommand command) {
            commands.add(command);
            return fail ? R.fail("rejected") : R.ok(Boolean.TRUE);
        }
    }
}
