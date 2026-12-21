package io.mango.authorization.doc;

import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * Registers the authorization API scope customizer for OpenAPI documents.
 */
@AutoConfiguration
@ConditionalOnClass(OperationCustomizer.class)
@ConditionalOnProperty(prefix = "mango.doc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MangoAuthorizationDocAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public MangoApiScopeOperationCustomizer mangoApiScopeOperationCustomizer(
            @Value("${mango.doc.module-grouping.include-scope-tags:true}") boolean includeScopeTags) {
        return new MangoApiScopeOperationCustomizer(includeScopeTags);
    }
}
