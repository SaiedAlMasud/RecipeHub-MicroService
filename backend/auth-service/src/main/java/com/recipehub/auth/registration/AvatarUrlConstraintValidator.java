package com.recipehub.auth.registration;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class AvatarUrlConstraintValidator implements ConstraintValidator<ValidAvatarUrl, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        return AvatarUrlPolicy.isValid(value);
    }
}
