package com.lasteat.registration.dto.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// 사업자등록번호·개업연월일은 필수다. 대표자 성명이 시연용 통과 값(NtsDemoPass)이면 비워도 된다
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = BusinessInfoRequiredValidator.class)
public @interface BusinessInfoRequired {

	String message() default "사업자 정보를 입력해 주세요.";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

}
