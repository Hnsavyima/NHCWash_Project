package com.nhcwash.backend.models.dtos;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Server-side guard for the withdrawal-consent requirement (Fix E): an order request is rejected by
 * bean validation unless {@code immediateExecutionConsent} is explicitly true, mirroring the client-side
 * disabled button. Runs the real Jakarta Bean Validation provider (Hibernate Validator).
 */
class OrderRequestDTOValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        if (factory != null) {
            factory.close();
        }
    }

    private static OrderRequestDTO orderWithOneItem() {
        OrderRequestDTO dto = new OrderRequestDTO();
        ItemRequestDTO item = new ItemRequestDTO();
        item.setServiceId(1L);
        item.setQuantity(2);
        dto.setItems(List.of(item));
        return dto;
    }

    @Test
    void rejectsOrderWithoutImmediateExecutionConsent() {
        // Checkbox unchecked / field omitted => primitive boolean defaults to false.
        OrderRequestDTO dto = orderWithOneItem();

        var violations = validator.validate(dto);

        assertThat(violations)
                .extracting(ConstraintViolation::getPropertyPath)
                .anyMatch(path -> path.toString().equals("immediateExecutionConsent"));
    }

    @Test
    void acceptsOrderWithImmediateExecutionConsent() {
        OrderRequestDTO dto = orderWithOneItem();
        dto.setImmediateExecutionConsent(true);

        var violations = validator.validate(dto);

        assertThat(violations).isEmpty();
    }
}
