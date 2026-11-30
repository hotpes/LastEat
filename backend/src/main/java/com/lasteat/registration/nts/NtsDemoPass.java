package com.lasteat.registration.nts;

import org.springframework.stereotype.Component;

// 시연·앱 연동 테스트용 통과 값(nts.demo-pass, 운영 NTS_DEMO_PASS). 대표자 성명 칸에 이 값을 넣으면
// 사업자번호·개업일 없이, 국세청 확인 없이 사장님 등록이 된다. 값은 레포에 쓰지 않고, 비우면 꺼진다.
@Component
public class NtsDemoPass {

	private final String value;

	public NtsDemoPass(NtsProperties properties) {
		String configured = properties.demoPass();
		this.value = configured == null || configured.isBlank() ? null : configured.strip();
	}

	public boolean isEnabled() {
		return value != null;
	}

	public boolean matches(String representativeName) {
		return value != null && representativeName != null && value.equals(representativeName.strip());
	}

}
