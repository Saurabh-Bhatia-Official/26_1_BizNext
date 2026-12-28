package com.biznext.erp.business;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Bean Validation constraint delegating business field checks to {@link BusinessValidator}.
 */
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = BusinessFieldConstraint.Validator.class)
public @interface BusinessFieldConstraint {
    FieldType value();

    String message() default "Invalid business field.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    enum FieldType {
        PHONE,
        EMAIL,
        GSTIN
    }

    class Validator implements ConstraintValidator<BusinessFieldConstraint, String> {
        private FieldType fieldType;

        @Override
        public void initialize(BusinessFieldConstraint annotation) {
            this.fieldType = annotation.value();
        }

        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            String error = switch (fieldType) {
                case PHONE -> BusinessValidator.validatePhone(value);
                case EMAIL -> BusinessValidator.validateEmail(value);
                case GSTIN -> BusinessValidator.validateGstin(value);
            };
            if (error == null) {
                return true;
            }
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(error).addConstraintViolation();
            return false;
        }
    }
}
