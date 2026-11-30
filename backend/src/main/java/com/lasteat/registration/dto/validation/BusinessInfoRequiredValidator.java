package com.lasteat.registration.dto.validation;

import com.lasteat.registration.dto.OwnerRegistrationRequest;
import com.lasteat.registration.nts.NtsDemoPass;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

// 빠진 칸마다 필드 오류(businessNumber, openDate)로 알려 준다. 응답 형식은 다른 @NotBlank 검증과 같다
public class BusinessInfoRequiredValidator
		implements ConstraintValidator<BusinessInfoRequired, OwnerRegistrationRequest> {

	private final NtsDemoPass demoPass;

	public BusinessInfoRequiredValidator(NtsDemoPass demoPass) {
		this.demoPass = demoPass;
	}

	@Override
	public boolean isValid(OwnerRegistrationRequest request, ConstraintValidatorContext context) {
		if (request == null || demoPass.matches(request.representativeName())) {
			return true;
		}
		boolean valid = true;
		context.disableDefaultConstraintViolation();
		if (request.businessNumber() == null || request.businessNumber().isBlank()) {
			addFieldError(context, "businessNumber", "사업자등록번호를 입력해 주세요.");
			valid = false;
		}
		if (request.openDate() == null) {
			addFieldError(context, "openDate", "개업연월일을 입력해 주세요.");
			valid = false;
		}
		return valid;
	}

	private static void addFieldError(ConstraintValidatorContext context, String field, String message) {
		context.buildConstraintViolationWithTemplate(message).addPropertyNode(field).addConstraintViolation();
	}

}
