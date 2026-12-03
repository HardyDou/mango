package io.mango.information.plain;

import io.mango.information.core.entity.InformationFormEntity;
import io.mango.information.core.mapper.InformationFormMapper;

import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 不在任何模块包声明里的服务：没有模块配置时按主库处理。
 */
public class PlainTransactionalProbe {

    private final InformationFormMapper formMapper;

    public PlainTransactionalProbe(InformationFormMapper formMapper) {
        this.formMapper = formMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public void insert(String code) {
        formMapper.insert(form(code));
    }

    private InformationFormEntity form(String code) {
        InformationFormEntity entity = new InformationFormEntity();
        entity.setTenantId("1");
        entity.setFormCode(code);
        entity.setFormName(code);
        entity.setDefinitionJson("{\"fields\":[]}");
        entity.setStatus("DRAFT");
        entity.setServerSecret("secret-" + code);
        entity.setServerSecretDigest("digest-" + code);
        LocalDateTime now = LocalDateTime.now();
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        entity.setCreatedBy(0L);
        entity.setUpdatedBy(0L);
        return entity;
    }
}
