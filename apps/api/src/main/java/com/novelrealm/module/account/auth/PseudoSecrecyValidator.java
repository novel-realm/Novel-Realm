package com.novelrealm.module.account.auth;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import com.novelrealm.module.account.user.UserEntity;

/**
 * Refuses a registration whose pseudo is its password, whatever the case: every member reads a pseudo. The app up to
 * 1.12.0 asks the pseudo under the password, where a form usually asks to type the password again.
 */
public class PseudoSecrecyValidator implements ConstraintValidator<PseudoSecrecyValidator.PseudoKeepsPassword, RegisterRequest> {

    /** A missing pseudo or password is left to {@code @NotBlank}. */
    @Override
    public boolean isValid(RegisterRequest request, ConstraintValidatorContext context) {
        if (request.pseudo() == null || request.password() == null
                || !request.pseudo().equalsIgnoreCase(UserEntity.normalizePseudo(request.password()))) {
            return true;
        }

        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode("pseudo").addConstraintViolation();

        return false;
    }

    @Documented
    @Constraint(validatedBy = PseudoSecrecyValidator.class)
    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    public @interface PseudoKeepsPassword {

        String message() default "{PSEUDO_IS_PASSWORD}";

        Class<?>[] groups() default {};

        Class<? extends Payload>[] payload() default {};
    }
}
