package com.traveltogether.global.validation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/** 욕설·음란·혐오 표현이 없어야 한다. 후기와 이름에 붙인다. 초대받은 멤버끼리만 보는 채팅에는 붙이지 않는다. null은 통과한다 */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = NoProfanity.Validator.class)
public @interface NoProfanity {

	/** 앱이 팝업에 그대로 보여 준다 */
	String message() default "부적절한 표현이 들어 있습니다. 고쳐서 다시 시도해 주세요.";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	class Validator implements ConstraintValidator<NoProfanity, String> {

		@Override
		public boolean isValid(String value, ConstraintValidatorContext context) {
			return !ProfanityFilter.contains(value);
		}
	}
}
