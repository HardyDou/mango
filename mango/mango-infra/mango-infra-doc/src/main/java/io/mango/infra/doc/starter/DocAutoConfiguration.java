package io.mango.infra.doc.starter;

import io.mango.infra.module.starter.ModuleAutoConfiguration;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.AutoConfigureBefore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Import;

/**
 * API 文档自动配置。
 * <p>
 * 该模块只提供 OpenAPI/Swagger 开发体验，不参与核心运行时链路。
 *
 * @author Mango
 */
@AutoConfiguration
@AutoConfigureAfter(ModuleAutoConfiguration.class)
@AutoConfigureBefore(name = "org.springdoc.webmvc.core.configuration.MultipleOpenApiSupportConfiguration")
@ConditionalOnProperty(prefix = "mango.doc", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(DocProperties.class)
@Import(ModuleGroupedOpenApiRegistrar.class)
public class DocAutoConfiguration {

    public static final String AUTHORIZATION_HEADER_SCHEME = "Authorization";

    @Bean
    public OpenAPI mangoOpenAPI(DocProperties properties) {
        return new OpenAPI()
                .info(new Info()
                        .title(properties.getTitle())
                        .description(properties.getDescription())
                        .version(properties.getVersion())
                        .contact(new Contact()
                                .name(properties.getContact().getName())
                                .email(properties.getContact().getEmail()))
                        .license(new License()
                                .name(properties.getLicense())))
                .components(new Components()
                        .addSecuritySchemes(AUTHORIZATION_HEADER_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("Authorization")
                                .description("输入 Bearer <accessToken>，调试时会作为 Authorization 请求头发送")))
                .addSecurityItem(new SecurityRequirement().addList(AUTHORIZATION_HEADER_SCHEME));
    }

    @Bean
    @ConditionalOnProperty(prefix = "mango.doc.module-grouping", name = "include-default-group", havingValue = "true", matchIfMissing = true)
    public GroupedOpenApi publicApi(DocProperties properties, ObjectProvider<OperationCustomizer> customizers) {
        GroupedOpenApi.Builder builder = GroupedOpenApi.builder()
                .group(properties.getGroup())
                .pathsToMatch(properties.getPathsToMatch());
        customizers.orderedStream().forEach(builder::addOperationCustomizer);
        return builder.build();
    }

}
