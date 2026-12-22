package com.traveltogether.place.dto.response;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.place.enums.CategoryCode;

/**
 * 장소 상세의 실시간 정보 (TourAPI). 카테고리마다 키 이름이 다른 TourAPI 응답을 이 모양 하나로 맞춘다.
 * VWorld 장소이거나 TourAPI를 부르지 못하면 이 DTO 자체를 내려주지 않는다(null).
 *
 * @param overview 소개글 (detailCommon2)
 * @param openTime 영업·운영 시간. 없는 카테고리는 null
 * @param restDate 휴무일. 없는 카테고리는 null
 * @param extras   카테고리별 추가 정보 (대표 메뉴, 행사 기간 등). 없으면 빈 목록
 */
public record GetPlaceDetailResponseDto(String overview,
										@JsonProperty("open_time") String openTime,
										@JsonProperty("rest_date") String restDate,
										List<Extra> extras) {

	/** 라벨과 값 한 쌍. 프론트는 그대로 그리기만 한다 */
	public record Extra(String label, String value) {
	}

	/**
	 * TourAPI 응답으로 만든다.
	 *
	 * @param category 우리 DB의 카테고리. CAFE는 TourAPI에서 음식점(39)이라 FOOD와 같이 처리한다
	 * @param overview detailCommon2의 overview
	 * @param intro    detailIntro2의 item 하나 (모든 값이 문자열). 못 받았으면 null
	 */
	public static GetPlaceDetailResponseDto of(CategoryCode category, String overview, Map<String, String> intro) {
		Map<String, String> fields = intro == null ? Map.of() : intro;
		String cleanOverview = clean(overview);

		return switch (category) {
			case FOOD, CAFE -> new GetPlaceDetailResponseDto(cleanOverview,
				text(fields, "opentimefood"),
				text(fields, "restdatefood"),
				extras(extra("대표 메뉴", text(fields, "firstmenu")),
					extra("취급 메뉴", text(fields, "treatmenu"))));
			case TOUR -> new GetPlaceDetailResponseDto(cleanOverview,
				null,
				text(fields, "restdate"),
				List.of());
			case FESTIVAL -> new GetPlaceDetailResponseDto(cleanOverview,
				text(fields, "playtime"),
				null,
				extras(extra("행사 기간", period(text(fields, "eventstartdate"), text(fields, "eventenddate"))),
					extra("행사 장소", text(fields, "eventplace")),
					extra("프로그램", text(fields, "program")),
					extra("이용 요금", text(fields, "usetimefestival"))));
			case LEISURE -> new GetPlaceDetailResponseDto(cleanOverview,
				text(fields, "usetimeleports"),
				text(fields, "restdateleports"),
				List.of());
			case SHOP -> new GetPlaceDetailResponseDto(cleanOverview,
				text(fields, "opentime"),
				text(fields, "restdateshopping"),
				List.of());
			// 숙소는 보여줄 만한 소개 정보가 없어 overview만 내려준다
			case LODGING -> new GetPlaceDetailResponseDto(cleanOverview, null, null, List.of());
		};
	}

	/** 값이 있는 것만 모은다 */
	private static List<Extra> extras(Extra... candidates) {
		List<Extra> extras = new ArrayList<>();
		for (Extra candidate : candidates) {
			if (candidate != null) {
				extras.add(candidate);
			}
		}
		return extras;
	}

	/** 값이 비어 있으면 null */
	private static Extra extra(String label, String value) {
		return value == null ? null : new Extra(label, value);
	}

	private static String text(Map<String, String> fields, String key) {
		return clean(fields.get(key));
	}

	/** 앞뒤 공백을 지우고 빈 문자열은 null로 바꾼다. TourAPI 글에 섞인 줄바꿈·태그도 정리한다 */
	private static String clean(String value) {
		if (value == null) {
			return null;
		}
		String cleaned = value
			.replaceAll("(?i)<br\\s*/?>", "\n")
			.replaceAll("<[^>]+>", "")
			.strip();
		return cleaned.isEmpty() ? null : cleaned;
	}

	/** 'yyyyMMdd' 두 개를 '2026.09.11 ~ 2026.10.31'로 만든다. 하나만 있으면 그것만 쓴다 */
	private static String period(String start, String end) {
		if (start == null) {
			return formatDate(end);
		}
		if (end == null) {
			return formatDate(start);
		}
		return formatDate(start) + " ~ " + formatDate(end);
	}

	private static String formatDate(String date) {
		if (date == null || !date.matches("\\d{8}")) {
			return date;
		}
		return date.substring(0, 4) + "." + date.substring(4, 6) + "." + date.substring(6, 8);
	}
}
