package com.lasteat.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lasteat.TestcontainersConfiguration;
import com.lasteat.auth.jwt.AuthMember;
import com.lasteat.auth.jwt.JwtProvider;
import com.lasteat.auth.repository.RefreshTokenRepository;
import com.lasteat.member.entity.AuthProvider;
import com.lasteat.member.entity.Member;
import com.lasteat.member.entity.MemberRole;
import com.lasteat.member.repository.MemberRepository;
import com.lasteat.registration.nts.NtsClient;
import com.lasteat.store.entity.Store;
import com.lasteat.store.repository.StoreImageRepository;
import com.lasteat.store.repository.StoreRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// 시연 모드(nts.demo-pass): 대표자 성명이 통과 값이면 사업자번호·개업일 없이, 국세청 확인 없이 등록된다
@SpringBootTest(properties = {"lasteat.scheduler.enabled=false", "nts.demo-pass=" + OwnerRegistrationDemoPassIntegrationTest.DEMO_PASS})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class OwnerRegistrationDemoPassIntegrationTest {

	static final String DEMO_PASS = "test-demo-pass";

	private static final String BODY_WITHOUT_BUSINESS_INFO = """
			{"businessNumber": "", "openDate": null, "representativeName": " %s ",
			 "storeName": "시연 가게", "category": "KOREAN", "address": "서울 동작구 상도로 1",
			 "lat": 37.4972, "lng": 126.9575}
			""";

	private static final String BODY_WITH_BUSINESS_NUMBER = """
			{"businessNumber": "%s", "openDate": "2021-03-15", "representativeName": "%s",
			 "storeName": "시연 가게", "category": "KOREAN", "address": "서울 동작구 상도로 1",
			 "lat": 37.4972, "lng": 126.9575}
			""";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtProvider jwtProvider;

	@MockitoBean
	private NtsClient ntsClient;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private StoreRepository storeRepository;

	@Autowired
	private StoreImageRepository storeImageRepository;

	@BeforeEach
	void setUp() {
		cleanUp();
	}

	@AfterEach
	void tearDown() {
		cleanUp();
	}

	@Test
	void 통과_값이면_사업자_정보_없이_국세청_확인_없이_등록된다() throws Exception {
		Member customer = saveMember("2001");

		String body = register(customer, BODY_WITHOUT_BUSINESS_INFO.formatted(DEMO_PASS))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.accessToken").isString())
				.andReturn().getResponse().getContentAsString();

		verify(ntsClient, never()).verify(any());
		Number storeId = JsonPath.read(body, "$.data.storeId");
		Store store = storeRepository.findById(storeId.longValue()).orElseThrow();
		assertThat(store.getBusinessNumber()).isNull();
		assertThat(store.getName()).isEqualTo("시연 가게");
		assertThat(memberRepository.findById(customer.getId())).get()
				.extracting(Member::getRole).isEqualTo(MemberRole.OWNER);
	}

	@Test
	void 통과_값으로는_여러_번_등록해도_중복으로_막히지_않는다() throws Exception {
		register(saveMember("2001"), BODY_WITHOUT_BUSINESS_INFO.formatted(DEMO_PASS)).andExpect(status().isOk());
		register(saveMember("2002"), BODY_WITHOUT_BUSINESS_INFO.formatted(DEMO_PASS)).andExpect(status().isOk());

		assertThat(storeRepository.findAll()).hasSize(2);
	}

	@Test
	void 통과_값이면_사업자번호를_넣어도_저장하지_않고_국세청에_묻지_않는다() throws Exception {
		Member customer = saveMember("2001");

		register(customer, BODY_WITH_BUSINESS_NUMBER.formatted("123-45-67890", DEMO_PASS))
				.andExpect(status().isOk());

		verify(ntsClient, never()).verify(any());
		assertThat(storeRepository.findAll()).singleElement()
				.extracting(Store::getBusinessNumber).isNull();
	}

	@Test
	void 통과_값이어도_사업자번호_형식이_틀리면_INVALID_INPUT이다() throws Exception {
		register(saveMember("2001"), BODY_WITH_BUSINESS_NUMBER.formatted("123-45", DEMO_PASS))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

		assertThat(storeRepository.findAll()).isEmpty();
	}

	@Test
	void 통과_값이_아니면_사업자번호_빈칸은_INVALID_INPUT이다() throws Exception {
		register(saveMember("2001"), BODY_WITHOUT_BUSINESS_INFO.formatted("홍길동"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

		verify(ntsClient, never()).verify(any());
		assertThat(storeRepository.findAll()).isEmpty();
	}

	private ResultActions register(Member member, String body) throws Exception {
		String token = jwtProvider.issueAccessToken(new AuthMember(member.getId(), member.getRole()));
		return mockMvc.perform(post("/api/v1/owner/registration")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private Member saveMember(String providerId) {
		return memberRepository.save(Member.builder().provider(AuthProvider.KAKAO).providerId(providerId)
				.nickname(providerId).role(MemberRole.CONSUMER).build());
	}

	private void cleanUp() {
		storeImageRepository.deleteAllInBatch();
		storeRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

}
