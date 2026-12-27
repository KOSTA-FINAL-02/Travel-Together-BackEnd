package com.traveltogether.global.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.text.Normalizer;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.traveltogether.chat.dto.request.CreateMessageRequestDto;
import com.traveltogether.member.dto.request.CreateMemberRequestDto;
import com.traveltogether.member.dto.request.UpdateMemberRequestDto;
import com.traveltogether.place.dto.request.CreateReviewRequestDto;
import com.traveltogether.place.dto.request.UpdateReviewRequestDto;
import com.traveltogether.trip.dto.request.CreateTripRequestDto;
import com.traveltogether.trip.dto.request.UpdateTripRequestDto;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

/** 금칙어 검사 테스트 */
class ProfanityFilterTest {

	private static final String BAD = "시발";

	@ParameterizedTest
	@ValueSource(strings = {
		"시발", "아시발 비 온다", "진짜 시발놈이네", "시1발", "시.발", "씨발", "씨~팔", "개씨발", "ㅋㅋㅅㅂㅋㅋ", "ㅅㅂ", "ㅆㅂ", "ㅂㅅ",
		"병신", "병.신", "븅신", "개새끼", "개 같은 개쌔끼", "이새끼야", "지랄하네", "좆같다", "쌍년", "미친년", "느금마", "니애미",
		"섹스", "야동 볼래", "조건만남", "창녀", "짱깨", "쪽바리", "한남충", "맘충", "김치녀",
		"Fuck you", "what the f*u*c*k", "bullshit", "BITCH", "porn"
	})
	void blockProfanityTest(String text) {
		assertThat(ProfanityFilter.contains(text)).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"8시발 KTX 타자", "10시 발 비행기", "시발역에서 만나", "여행의 시발점", "다시 발표할게", "다시발견한 맛집", "역시발리", "다시빨리 와",
		"개시발표", "내일 날씨발표 봤어?", "아저씨 발 조심", "글씨 빨간색으로", "질병신고", "감염병신고", "발병신고", "새끼 고양이 귀여워",
		"이새끼손가락", "귤 3개세끼", "보지 말고 자지 말고 놀자", "에섹스", "가야동 맛집", "독자위치", "자위대", "거창녀석", "북한강간다",
		"핸드폰 맘충전", "5개년 계획", "시장 구경", "버스 ㄱㄱ", "ㅇㅅㅂㅈ", "ㅋㅋㅋ", "ㅇㅋ", "바보야 늦었잖아", "shiitake", "class pass", "Scunthorpe"
	})
	void allowNormalTextTest(String text) {
		assertThat(ProfanityFilter.contains(text)).isFalse();
	}

	/** 자음과 모음이 나뉘어 와도 막고, 값이 없으면 통과한다 */
	@Test
	void normalizeTest() {
		assertThat(ProfanityFilter.contains(Normalizer.normalize(BAD, Normalizer.Form.NFD))).isTrue();
		assertThat(ProfanityFilter.contains(null)).isFalse();
	}

	/** 후기와 이름은 검사하고, 초대받은 멤버끼리만 보는 채팅은 검사하지 않는다 */
	@ParameterizedTest
	@MethodSource("requestsWithProfanity")
	void validateRequestTest(Object request) {
		try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
			assertThat(factory.getValidator().validate(request))
				.anyMatch(violation -> violation.getMessage().startsWith("부적절한 표현"));
			assertThat(factory.getValidator().validate(new CreateMessageRequestDto(BAD))).isEmpty();
		}
	}

	private static Stream<Object> requestsWithProfanity() {
		return Stream.of(
			new CreateReviewRequestDto(BAD, List.of()),
			new UpdateReviewRequestDto(BAD, List.of()),
			new CreateMemberRequestDto("a@test.com", "password1!", BAD),
			new UpdateMemberRequestDto(BAD, null, null, null),
			new CreateTripRequestDto(BAD, 3),
			new UpdateTripRequestDto(BAD, null, null, null));
	}
}
