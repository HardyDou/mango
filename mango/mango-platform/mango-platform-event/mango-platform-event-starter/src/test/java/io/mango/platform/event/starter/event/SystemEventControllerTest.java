package io.mango.platform.event.starter.event;

import io.mango.platform.event.core.event.ISystemEventService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.lang.reflect.Method;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SystemEventControllerTest {

    @Test
    void apiOwnedValidation_appliesWithoutControllerConstraintRedefinition() throws Exception {
        ISystemEventService service = Mockito.mock(ISystemEventService.class);
        SystemEventController controller = new SystemEventController(service);
        Method detail = SystemEventController.class.getMethod("detail", String.class);
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            Set<ConstraintViolation<SystemEventController>> violations = validator.forExecutables()
                    .validateParameters(controller, detail, new Object[]{" "});

            assertThat(violations).extracting(ConstraintViolation::getMessage).containsExactly("消息 ID 不能为空");
        }
    }
}
