package com.traveltogether.assistant.tool;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.traveltogether.course.dto.response.GetCoursePlaceInfoResponseDto;

class PlaceEnvironmentTest {

	/** 이름으로 실외를 구분하고, 단서가 없거나 실내 말이 섞인 곳과 식당은 실외로 보지 않는다 */
	@Test
	void isOutdoorTest() {
		assertThat(isOutdoor("해운대해수욕장", "TOUR")).isTrue();
		assertThat(isOutdoor("경복궁", "TOUR")).isTrue();
		assertThat(isOutdoor("한라산", "TOUR")).isTrue();
		assertThat(isOutdoor("국립중앙박물관", "TOUR")).isFalse();
		assertThat(isOutdoor("올림픽공원 소마미술관", "TOUR")).isFalse();
		assertThat(isOutdoor("전동성당", "TOUR")).isFalse();
		assertThat(isOutdoor("해변식당", "FOOD")).isFalse();
	}

	private boolean isOutdoor(String name, String category) {
		return PlaceEnvironment.isOutdoor(
			new GetCoursePlaceInfoResponseDto(1L, name, category, null, null, null, null));
	}
}
