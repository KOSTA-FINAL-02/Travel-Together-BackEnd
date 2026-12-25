package com.traveltogether.assistant.tool;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import com.traveltogether.course.dto.response.GetCoursePlaceInfoResponseDto;

/** 장소 이름으로 실내·실외를 구분한다. 이름에 단서가 없는 곳은 어느 쪽도 아니다 */
public final class PlaceEnvironment {

	/** 이름에 하나라도 들어가면 실내 */
	static final List<String> INDOOR_WORDS = List.of("박물관", "미술관", "전시관", "기념관", "과학관", "문학관", "역사관",
		"체험관", "아쿠아리움", "아쿠아플라넷", "수족관", "갤러리", "아트센터", "문화센터", "공연장", "아트홀", "영화관", "시네마", "CGV", "메가박스",
		"볼링", "방탈출", "찜질", "실내");

	private static final Pattern INDOOR = Pattern.compile(String.join("|", INDOOR_WORDS));
	private static final Pattern OUTDOOR = Pattern.compile("야외|해변|해수욕장|해안|공원|계곡|폭포|수목원|식물원|동물원|정원|둘레길|올레"
		+ "|산책로|숲|휴양림|캠핑|야영장|골프|호수|저수지|유적|산성|오름|등대|출렁다리|케이블카|레일바이크|광장|마을|(산|봉|섬|궁)$");
	/** 음식점·카페·숙소·쇼핑은 이름과 관계없이 실외로 보지 않는다 */
	private static final Set<String> OUTDOOR_CATEGORIES = Set.of("TOUR", "LEISURE", "FESTIVAL");
	private static final Set<String> INDOOR_CATEGORIES = Set.of("TOUR", "LEISURE");

	private PlaceEnvironment() {
	}

	/** 실내를 뜻하는 말도 함께 있으면(예: 공원 안 미술관) 실외로 보지 않는다 */
	public static boolean isOutdoor(GetCoursePlaceInfoResponseDto place) {
		return place.categoryName() != null && OUTDOOR_CATEGORIES.contains(place.categoryName())
			&& hasOutdoorWord(place.placeName()) && !INDOOR.matcher(place.placeName()).find();
	}

	/** 실내 추천의 대상이 되는 관광지·레저만 본다. 이름에 "박물관"이 든 카페는 박물관이 아니다 */
	static boolean isIndoor(GetCoursePlaceInfoResponseDto place) {
		return place.categoryName() != null && INDOOR_CATEGORIES.contains(place.categoryName())
			&& INDOOR.matcher(place.placeName()).find();
	}

	static boolean hasOutdoorWord(String placeName) {
		return OUTDOOR.matcher(placeName.strip()).find();
	}
}
