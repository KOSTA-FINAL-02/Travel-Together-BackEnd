package com.traveltogether.place.dto.response;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.traveltogether.place.enums.CategoryCode;

import tools.jackson.databind.json.JsonMapper;

/** TourAPI detailIntro2 응답(카테고리별 실제 샘플)이 하나의 모양으로 정리되는지 확인한다 */
class GetPlaceDetailResponseDtoTest {

	/** 음식점: 영업시간·휴무일과 메뉴 두 개를 담는다 */
	@Test
	void foodDetailTest() {
		Map<String, String> intro = Map.of(
			"firstmenu", "단풍미락정식",
			"treatmenu", "산채한정식 / 귀리떡갈비정식 / 쌍화차묵은지삼합정식 등",
			"opentimefood", "10:00~19:00 (마지막 주문 18:00)",
			"restdatefood", "매주 화요일",
			"parkingfood", "가능",
			"infocenterfood", "063-538-8981");

		GetPlaceDetailResponseDto dto = GetPlaceDetailResponseDto.of(CategoryCode.FOOD, "소개글", intro);

		assertThat(dto.overview()).isEqualTo("소개글");
		assertThat(dto.openTime()).isEqualTo("10:00~19:00 (마지막 주문 18:00)");
		assertThat(dto.restDate()).isEqualTo("매주 화요일");
		assertThat(dto.extras()).containsExactly(
			new GetPlaceDetailResponseDto.Extra("대표 메뉴", "단풍미락정식"),
			new GetPlaceDetailResponseDto.Extra("취급 메뉴", "산채한정식 / 귀리떡갈비정식 / 쌍화차묵은지삼합정식 등"));
	}

	/** 카페는 TourAPI에서 음식점이라 같은 키로 읽고, 비어 있는 휴무일은 null이 된다 */
	@Test
	void cafeDetailTest() {
		Map<String, String> intro = Map.of(
			"firstmenu", "아메리카노",
			"treatmenu", "주스, 에이드, 빙수",
			"opentimefood", "매일 05:00~21:00",
			"restdatefood", "");

		GetPlaceDetailResponseDto dto = GetPlaceDetailResponseDto.of(CategoryCode.CAFE, null, intro);

		assertThat(dto.overview()).isNull();
		assertThat(dto.openTime()).isEqualTo("매일 05:00~21:00");
		assertThat(dto.restDate()).isNull();
		assertThat(dto.extras()).hasSize(2);
	}

	/** 관광지는 휴무일만 쓴다 */
	@Test
	void tourDetailTest() {
		Map<String, String> intro = Map.of("restdate", "연중무휴", "usetime", "상시 개방", "parking", "가능");

		GetPlaceDetailResponseDto dto = GetPlaceDetailResponseDto.of(CategoryCode.TOUR, "소개글", intro);

		assertThat(dto.openTime()).isNull();
		assertThat(dto.restDate()).isEqualTo("연중무휴");
		assertThat(dto.extras()).isEmpty();
	}

	/** 축제는 시간을 영업시간 자리에, 기간·장소·프로그램·요금은 추가 정보에 담는다 */
	@Test
	void festivalDetailTest() {
		Map<String, String> intro = Map.of(
			"eventstartdate", "20260911",
			"eventenddate", "20261031",
			"playtime", "15:00~21:00",
			"eventplace", "여문문화의거리",
			"program", "- 주요 프로그램 : 개회식 / 폐회식\n- 부대 행사 및 프로그램 : 프리마켓 등",
			"usetimefestival", "무료",
			"sponsor1", "여수시");

		GetPlaceDetailResponseDto dto = GetPlaceDetailResponseDto.of(CategoryCode.FESTIVAL, "소개글", intro);

		assertThat(dto.openTime()).isEqualTo("15:00~21:00");
		assertThat(dto.restDate()).isNull();
		assertThat(dto.extras()).containsExactly(
			new GetPlaceDetailResponseDto.Extra("행사 기간", "2026.09.11 ~ 2026.10.31"),
			new GetPlaceDetailResponseDto.Extra("행사 장소", "여문문화의거리"),
			new GetPlaceDetailResponseDto.Extra("프로그램",
				"- 주요 프로그램 : 개회식 / 폐회식\n- 부대 행사 및 프로그램 : 프리마켓 등"),
			new GetPlaceDetailResponseDto.Extra("이용 요금", "무료"));
	}

	/** 행사 종료일만 있어도 기간 항목은 만들어진다 */
	@Test
	void festivalPeriodOnlyEndDateTest() {
		GetPlaceDetailResponseDto dto = GetPlaceDetailResponseDto.of(CategoryCode.FESTIVAL, null,
			Map.of("eventenddate", "20261031"));

		assertThat(dto.extras()).containsExactly(new GetPlaceDetailResponseDto.Extra("행사 기간", "2026.10.31"));
	}

	/** 레저는 이용시간과 휴무일을 쓴다 */
	@Test
	void leisureDetailTest() {
		Map<String, String> intro = Map.of("restdateleports", "연중무휴", "usetimeleports", "- 입실 12:00- 퇴실 11:00");

		GetPlaceDetailResponseDto dto = GetPlaceDetailResponseDto.of(CategoryCode.LEISURE, null, intro);

		assertThat(dto.openTime()).isEqualTo("- 입실 12:00- 퇴실 11:00");
		assertThat(dto.restDate()).isEqualTo("연중무휴");
	}

	/** 쇼핑은 opentime과 restdateshopping을 쓴다 */
	@Test
	void shopDetailTest() {
		Map<String, String> intro = Map.of("opentime", "09:00 ~ 18:00", "restdateshopping", "매주 토, 일요일");

		GetPlaceDetailResponseDto dto = GetPlaceDetailResponseDto.of(CategoryCode.SHOP, null, intro);

		assertThat(dto.openTime()).isEqualTo("09:00 ~ 18:00");
		assertThat(dto.restDate()).isEqualTo("매주 토, 일요일");
	}

	/** 숙소는 소개글만 내려준다 */
	@Test
	void lodgingDetailTest() {
		GetPlaceDetailResponseDto dto = GetPlaceDetailResponseDto.of(CategoryCode.LODGING, "소개글",
			Map.of("roomcount", "1 실", "checkintime", ""));

		assertThat(dto.overview()).isEqualTo("소개글");
		assertThat(dto.openTime()).isNull();
		assertThat(dto.restDate()).isNull();
		assertThat(dto.extras()).isEmpty();
	}

	/** 소개 정보를 못 받아도(null) 소개글은 남는다 */
	@Test
	void nullIntroTest() {
		GetPlaceDetailResponseDto dto = GetPlaceDetailResponseDto.of(CategoryCode.FOOD, "소개글", null);

		assertThat(dto.overview()).isEqualTo("소개글");
		assertThat(dto.openTime()).isNull();
		assertThat(dto.extras()).isEmpty();
	}

	/** 줄바꿈 태그는 줄바꿈으로, 나머지 태그는 지운다 */
	@Test
	void htmlCleanTest() {
		GetPlaceDetailResponseDto dto = GetPlaceDetailResponseDto.of(CategoryCode.SHOP, "첫 줄<br />둘째 줄<b>강조</b>",
			Map.of("opentime", "09:00~18:00<br>월요일 휴무"));

		assertThat(dto.overview()).isEqualTo("첫 줄\n둘째 줄강조");
		assertThat(dto.openTime()).isEqualTo("09:00~18:00\n월요일 휴무");
	}

	/** JSON 필드는 snake_case로 나간다 */
	@Test
	void jsonFieldNameTest() {
		GetPlaceDetailResponseDto dto = GetPlaceDetailResponseDto.of(CategoryCode.FOOD, "소개글",
			Map.of("opentimefood", "10:00~19:00", "restdatefood", "매주 화요일"));

		String json = JsonMapper.builder().build().writeValueAsString(dto);

		assertThat(json).contains("\"open_time\":\"10:00~19:00\"", "\"rest_date\":\"매주 화요일\"", "\"extras\":[]");
	}
}
