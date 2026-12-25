package com.traveltogether.assistant.tool;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import com.traveltogether.course.dto.response.GetCoursePlaceInfoResponseDto;
import com.traveltogether.course.dto.response.GetCoursePlaceResponseDto;
import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.course.service.CourseService;
import com.traveltogether.place.dto.response.GetBookmarksResponseDto;
import com.traveltogether.place.dto.response.GetReviewResponseDto;
import com.traveltogether.place.dto.response.GetTripPlacesResponseDto;
import com.traveltogether.place.enums.CategoryCode;
import com.traveltogether.place.service.BookmarkService;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.place.service.ReviewService;
import com.traveltogether.trip.dto.response.GetTripDetailResponseDto;
import com.traveltogether.trip.service.TripService;

import lombok.RequiredArgsConstructor;

/** 장소를 찾는 도구 */
@Component
@RequiredArgsConstructor
public class PlaceTools {

	private static final int SEARCH_SIZE = 15;
	/** 모델에 보내는 장소당 리뷰 본문 수와 길이. 리뷰가 많아져도 요청 크기가 계속 늘지 않게 자른다 */
	private static final int REVIEW_SIZE = 3;
	private static final int REVIEW_LENGTH = 100;
	/** 한 번에 맞춰 보는 이름 수와 이름마다 돌려주는 후보 수 */
	private static final int MAX_NAMES = 30;
	private static final int MATCH_SIZE = 3;
	/** 동선 추천에서 거리순으로 가져오는 후보 수, 그중 돌려주는 수, 받는 검색어 수 */
	private static final int NEAR_CANDIDATE_SIZE = 15;
	private static final int RECOMMEND_SIZE = 5;
	private static final int MAX_KEYWORDS = 5;
	/** 거리 차이가 이 안이면 비슷하다고 보고 북마크·리뷰로 순서를 정한다 */
	private static final int SIMILAR_DISTANCE = 100;
	/** 이름이 비슷한 두 장소가 이 안에 있으면 같은 곳으로 본다 */
	private static final int SAME_PLACE_DISTANCE = 300;
	private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

	private static final String NO_REGION = "여행 지역이 아직 정해지지 않아 장소를 검색하지 않았습니다. 방장이 여행 지역을 설정해야 합니다.";

	private final PlaceService placeService;
	private final TripService tripService;
	private final ReviewService reviewService;
	private final CourseService courseService;
	private final BookmarkService bookmarkService;

	@Tool(description = "현재 일정의 동선에서 가까운 장소를 최대 5곳 추천한다. 그날 코스에 담긴 장소 중 가장 가까운 곳까지의 직선거리로 순위를 정하고, 이미 코스에 담긴 곳은 뺀다. 일정 근처에서 갈 곳을 추천해 달라고 하면 이 도구를 쓴다")
	public RecommendResult recommendNearCourse(
		@ToolParam(description = "이름에 들어갈 검색어들. 하나라도 맞으면 찾는다. 예: 빵집은 빵, 베이커리, 제과, 브레드. 분류만으로 찾을 때는 비운다", required = false) List<String> keywords,
		@ToolParam(description = "장소 분류. 빵집처럼 여러 분류에 있는 곳은 비운다", required = false) CategoryCode category,
		@ToolParam(description = "몇 일차 동선에서 찾을지. 사용자가 말하지 않았으면 비운다", required = false) Integer day,
		ToolContext context) {

		Long memberId = AssistantToolContext.memberId(context);
		Long tripId = AssistantToolContext.tripId(context);
		GetTripDetailResponseDto trip = tripService.getTripDetail(memberId, tripId);
		if (trip.regionId() == null) {
			return RecommendResult.of(NO_REGION);
		}
		List<String> words = keywords == null ? List.of() : keywords.stream()
			.filter(word -> word != null && !word.isBlank())
			.limit(MAX_KEYWORDS)
			.toList();
		if (words.isEmpty() && category == null) {
			return RecommendResult.of("검색어나 분류 중 하나는 있어야 합니다.");
		}

		List<GetCourseResponseDto> courses = courseService.getCourses(tripId, memberId);
		List<GetCourseResponseDto> targets = findTargetCourses(courses, day);
		if (targets.isEmpty()) {
			return RecommendResult.of("기준으로 삼을 코스 장소가 없습니다. searchPlaces로 찾으세요.");
		}
		List<Long> registered = getRegisteredPlaceIds(courses);
		List<PlaceService.Point> points = toPoints(targets);
		Long categoryId = category == null ? null : placeService.getCategoryId(category);
		List<Recommendation> places = toRecommendations(placeService.getTripPlacesNearPoints(memberId, tripId,
			trip.regionId(), categoryId, words, points, registered, NEAR_CANDIDATE_SIZE), targets);
		if (!places.isEmpty()) {
			AssistantToolContext.recommendations(context).set(places);
		}
		return new RecommendResult(null, places);
	}

	/**
	 * 날씨가 나쁜 날에 대신 갈 실내 장소를 최대 5곳 추천한다. 모델이 아니라 서버가 부른다.
	 * outdoorCourse는 날씨가 나쁜 실외 장소만 남긴 일차이고, 그 장소들에서 가까운 순서로 고른다
	 */
	public RecommendResult recommendIndoor(Long memberId, Long tripId, GetCourseResponseDto outdoorCourse) {
		GetTripDetailResponseDto trip = tripService.getTripDetail(memberId, tripId);
		if (trip.regionId() == null) {
			return RecommendResult.of(NO_REGION);
		}
		List<GetCourseResponseDto> courses = courseService.getCourses(tripId, memberId);
		List<Long> registered = getRegisteredPlaceIds(courses);
		// 이미 갈 실내 장소가 다른 ID로도 저장되어 있을 수 있어 이름과 위치로도 뺀다
		List<GetCoursePlaceInfoResponseDto> registeredIndoors = courses.stream()
			.flatMap(course -> course.places().stream())
			.map(GetCoursePlaceResponseDto::place)
			.filter(PlaceEnvironment::isIndoor)
			.toList();
		List<PlaceService.Point> points = toPoints(List.of(outdoorCourse));
		// 분류 없이 찾으면 이름에 "박물관"이 든 식당도 나온다
		List<GetTripPlacesResponseDto> candidates = Stream.of(CategoryCode.TOUR, CategoryCode.LEISURE)
			.flatMap(category -> placeService.getTripPlacesNearPoints(memberId, tripId, trip.regionId(),
				placeService.getCategoryId(category), PlaceEnvironment.INDOOR_WORDS, points, registered,
				NEAR_CANDIDATE_SIZE).stream())
			.filter(place -> !PlaceEnvironment.hasOutdoorWord(place.placeName()))
			.filter(place -> registeredIndoors.stream().noneMatch(other ->
				isSamePlace(place, other.placeName(), other.x(), other.y())))
			.toList();
		return new RecommendResult(null, toRecommendations(removeSamePlaces(candidates), List.of(outdoorCourse)));
	}

	/** 관광공사와 브이월드에 조금 다른 이름으로 따로 있는 같은 장소는 사진이 있는 쪽만 남긴다 */
	private List<GetTripPlacesResponseDto> removeSamePlaces(List<GetTripPlacesResponseDto> places) {
		List<GetTripPlacesResponseDto> kept = new ArrayList<>();
		places.stream()
			.sorted(Comparator.comparing(place -> place.thumbnailUrl() == null || place.thumbnailUrl().isBlank()))
			.filter(place -> kept.stream().noneMatch(other ->
				isSamePlace(place, other.placeName(), other.x(), other.y())))
			.forEach(kept::add);
		return kept;
	}

	private boolean isSamePlace(GetTripPlacesResponseDto place, String placeName, BigDecimal x, BigDecimal y) {
		String name = simplifyName(place.placeName());
		String otherName = simplifyName(placeName);
		// 빈 이름은 모든 이름에 들어 있어, 가까운 다른 장소까지 같은 곳으로 보게 된다
		if (name.isEmpty() || otherName.isEmpty()) {
			return false;
		}
		return (name.contains(otherName) || otherName.contains(name))
			&& distanceMeters(place.x(), place.y(), x, y) <= SAME_PLACE_DISTANCE;
	}

	/** 띄어쓰기와 괄호 안의 지역명을 뺀다. 예: "건강과 성 박물관(제주)" */
	private String simplifyName(String name) {
		return name.replaceAll("\\(.*?\\)|\\s", "");
	}

	private List<Long> getRegisteredPlaceIds(List<GetCourseResponseDto> courses) {
		return courses.stream()
			.flatMap(course -> course.places().stream())
			.map(coursePlace -> coursePlace.place().placeId())
			.distinct()
			.toList();
	}

	private List<PlaceService.Point> toPoints(List<GetCourseResponseDto> courses) {
		return courses.stream()
			.flatMap(course -> course.places().stream())
			.map(coursePlace -> new PlaceService.Point(coursePlace.place().x(), coursePlace.place().y()))
			.toList();
	}

	/** 가까운 순서로 고르고, 거리가 비슷하면 북마크와 리뷰가 많은 곳을 앞에 둔다 */
	private List<Recommendation> toRecommendations(List<GetTripPlacesResponseDto> candidates,
		List<GetCourseResponseDto> targets) {
		return candidates.stream()
			.map(place -> toRecommendation(place, targets))
			.sorted(Comparator.<Recommendation>comparingInt(place -> place.distanceMeters() / SIMILAR_DISTANCE)
				.thenComparing(Recommendation::bookmarked, Comparator.reverseOrder())
				.thenComparing(Recommendation::reviewCount, Comparator.reverseOrder())
				.thenComparingInt(Recommendation::distanceMeters))
			.limit(RECOMMEND_SIZE)
			.toList();
	}

	/** 일차를 말하면 그 일차, 아니면 여행 중에는 오늘 일차, 그 밖에는 장소가 담긴 모든 일차 */
	private List<GetCourseResponseDto> findTargetCourses(List<GetCourseResponseDto> courses, Integer day) {
		List<GetCourseResponseDto> filled = courses.stream()
			.filter(course -> !course.places().isEmpty())
			.toList();
		if (day != null) {
			return filled.stream().filter(course -> course.day().equals(day)).toList();
		}
		LocalDate today = LocalDate.now(ZONE);
		List<GetCourseResponseDto> todays = filled.stream().filter(course -> today.equals(course.date())).toList();
		return todays.isEmpty() ? filled : todays;
	}

	private Recommendation toRecommendation(GetTripPlacesResponseDto place, List<GetCourseResponseDto> targets) {
		NearestPlace nearest = targets.stream()
			.flatMap(course -> course.places().stream()
				.map(coursePlace -> new NearestPlace(course.day(), coursePlace.place().placeName(),
					distanceMeters(place.x(), place.y(), coursePlace.place().x(), coursePlace.place().y()))))
			.min(Comparator.comparingInt(NearestPlace::distanceMeters))
			.orElseThrow();
		List<GetReviewResponseDto> reviews = reviewService.getReviews(place.placeId());
		return new Recommendation(place.placeId(), place.placeName(), place.address(), place.thumbnailUrl(), nearest.day(),
			nearest.placeName(), nearest.distanceMeters(), place.isBookmarked(), reviews.size(),
			countChips(reviews), recentContents(reviews));
	}

	/** 두 좌표(x 경도, y 위도)의 직선거리. 여행 지역 안의 짧은 거리라 평면으로 근사한다 */
	static int distanceMeters(BigDecimal x1, BigDecimal y1, BigDecimal x2, BigDecimal y2) {
		double metersPerDegree = 111_320;
		double latitude = Math.toRadians((y1.doubleValue() + y2.doubleValue()) / 2);
		double width = (x1.doubleValue() - x2.doubleValue()) * Math.cos(latitude) * metersPerDegree;
		double height = (y1.doubleValue() - y2.doubleValue()) * metersPerDegree;
		return (int)Math.round(Math.hypot(width, height));
	}

	@Tool(description = "현재 여행 지역에서 장소를 최대 15개 찾는다. 카테고리로 거르거나 이름에 검색어가 들어간 곳을 찾는다. nearPlaceId를 주면 그 장소에서 가까운 순으로 찾는다. 장소마다 리뷰 수, 많이 선택된 리뷰 태그, 최근 리뷰를 함께 준다")
	public SearchResult searchPlaces(
		@ToolParam(description = "장소 이름에 들어갈 짧은 검색어. 예: 빵, 박물관. 카테고리만으로 찾을 때는 비운다", required = false) String keyword,
		@ToolParam(description = "장소 분류. 식당은 FOOD, 카페는 CAFE, 관광지는 TOUR", required = false) CategoryCode category,
		@ToolParam(description = "이 장소 근처를 찾을 때의 placeId. 점심 식당 다음에 갈 카페·가게를 찾을 때 쓴다", required = false) Long nearPlaceId,
		ToolContext context) {

		Long memberId = AssistantToolContext.memberId(context);
		Long tripId = AssistantToolContext.tripId(context);
		Long regionId = tripService.getTripDetail(memberId, tripId).regionId();
		// 지역 없이 조회하면 지역 조건이 빠져 전국 장소가 나온다
		if (regionId == null) {
			return new SearchResult(NO_REGION, List.of());
		}

		Long categoryId = category == null ? null : placeService.getCategoryId(category);
		List<GetTripPlacesResponseDto> found = nearPlaceId == null
			? placeService.getTripPlaces(memberId, tripId, regionId, categoryId, keyword,
				PageRequest.of(0, SEARCH_SIZE))
			: placeService.getNearbyTripPlaces(memberId, tripId, regionId, categoryId, keyword, nearPlaceId,
				SEARCH_SIZE);
		List<PlaceSummary> places = found.stream()
			.map(place -> {
				List<GetReviewResponseDto> reviews = reviewService.getReviews(place.placeId());
				return new PlaceSummary(place.placeId(), place.placeName(), place.address(), place.x(),
					place.y(), place.isBookmarked(), reviews.size(), countChips(reviews), recentContents(reviews));
			})
			.toList();
		return new SearchResult(null, places);
	}

	@Tool(description = "알고 있는 대표 명소·맛집·카페 이름들을 현재 여행 지역의 장소와 한 번에 맞춰 본다. 이름마다 후보를 최대 3개 돌려주고, 후보가 없으면 빈 목록이다. 일정을 짤 때 가장 먼저 쓴다")
	public MatchResult findPlacesByNames(
		@ToolParam(description = "찾을 곳들. 최대 30개") List<NameQuery> queries,
		ToolContext context) {

		Long memberId = AssistantToolContext.memberId(context);
		Long tripId = AssistantToolContext.tripId(context);
		Long regionId = tripService.getTripDetail(memberId, tripId).regionId();
		if (regionId == null) {
			return new MatchResult(NO_REGION, List.of());
		}

		List<NameMatch> matches = queries.stream()
			// 한 글자는 아무 곳에나 걸린다
			.filter(query -> query.name() != null && query.name().replace(" ", "").length() > 1)
			.limit(MAX_NAMES)
			.map(query -> {
				Long categoryId = query.category() == null ? null : placeService.getCategoryId(query.category());
				List<Candidate> candidates = placeService
					.getTripPlacesByName(memberId, tripId, regionId, categoryId, query.name(), MATCH_SIZE)
					.stream()
					.map(place -> new Candidate(place.placeId(), place.placeName(), place.address()))
					.toList();
				return new NameMatch(query.name(), candidates);
			})
			.toList();
		return new MatchResult(null, matches);
	}

	@Tool(description = "이 여행의 멤버들이 북마크한 장소를 모두 조회한다. 북마크한 곳으로 일정을 짜 달라고 하면 이 도구를 쓴다. courseDay는 이미 코스에 담긴 일차이고, 담기지 않았으면 null이다. 일정에 넣지 않을 후보 숙소와 여행 지역 밖의 장소는 이름만 따로 준다")
	public BookmarkResult getBookmarks(ToolContext context) {
		Long memberId = AssistantToolContext.memberId(context);
		Long tripId = AssistantToolContext.tripId(context);
		Long regionId = tripService.getTripDetail(memberId, tripId).regionId();
		if (regionId == null) {
			return new BookmarkResult(NO_REGION, List.of(), List.of(), List.of());
		}

		Map<Long, CategoryCode> categories = new HashMap<>();
		for (CategoryCode code : CategoryCode.values()) {
			categories.put(placeService.getCategoryId(code), code);
		}
		Map<Long, Integer> courseDays = new HashMap<>();
		courseService.getCourses(tripId, memberId).forEach(course -> course.places()
			.forEach(coursePlace -> courseDays.putIfAbsent(coursePlace.place().placeId(), course.day())));

		List<BookmarkedPlace> places = new ArrayList<>();
		List<String> lodgingCandidates = new ArrayList<>();
		List<String> outsideRegion = new ArrayList<>();
		for (GetBookmarksResponseDto bookmark : bookmarkService.getBookmarks(memberId, tripId)) {
			CategoryCode category = categories.get(bookmark.categoryId());
			Integer courseDay = courseDays.get(bookmark.placeId());
			if (!regionId.equals(bookmark.regionId())) {
				outsideRegion.add(bookmark.placeName());
			} else if (category == CategoryCode.LODGING && courseDay == null) {
				// 숙소는 비교하려고 여러 곳을 북마크하는 일이 많아, 코스에 담아 확정한 곳만 일정에 넣는다
				lodgingCandidates.add(bookmark.placeName());
			} else {
				places.add(new BookmarkedPlace(bookmark.placeId(), bookmark.placeName(), category, bookmark.address(),
					bookmark.x(), bookmark.y(), courseDay));
			}
		}
		return new BookmarkResult(null, places, lodgingCandidates, outsideRegion);
	}

	/** 태그(칩) 이름별 선택 횟수. 많은 순서 */
	private Map<String, Long> countChips(List<GetReviewResponseDto> reviews) {
		return reviews.stream()
			.flatMap(review -> review.reviewChips().stream())
			.collect(Collectors.groupingBy(GetReviewResponseDto.ReviewChipSummary::label, Collectors.counting()))
			.entrySet().stream()
			.sorted(Map.Entry.<String, Long>comparingByValue().reversed())
			.collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, Long::sum, LinkedHashMap::new));
	}

	/** 최근 리뷰 본문. 작성자 정보는 모델에 보내지 않는다 */
	private List<String> recentContents(List<GetReviewResponseDto> reviews) {
		return reviews.stream()
			.limit(REVIEW_SIZE)
			.map(GetReviewResponseDto::content)
			.map(content -> content.length() > REVIEW_LENGTH ? content.substring(0, REVIEW_LENGTH) : content)
			.toList();
	}

	private record NearestPlace(int day, String placeName, int distanceMeters) {
	}

	/** notice는 추천하지 못한 이유. 추천했으면 null */
	public record RecommendResult(String notice, List<Recommendation> places) {

		static RecommendResult of(String notice) {
			return new RecommendResult(notice, List.of());
		}
	}

	/** nearPlaceName은 day일차 코스에서 가장 가까운 장소, distanceMeters는 그곳까지의 직선거리 */
	public record Recommendation(Long placeId, String placeName, String address, String thumbnailUrl, int day,
		String nearPlaceName, int distanceMeters, boolean bookmarked, int reviewCount, Map<String, Long> reviewChips,
		List<String> recentReviews) {
	}

	public record NameQuery(
		@ToolParam(description = "지역명을 뺀 장소 고유 이름. 예: 경기전, 전동성당") String name,
		@ToolParam(description = "장소 분류. 식당은 FOOD, 카페는 CAFE, 관광지는 TOUR, 가게는 SHOP", required = false) CategoryCode category) {
	}

	public record MatchResult(String notice, List<NameMatch> matches) {
	}

	public record NameMatch(String name, List<Candidate> candidates) {
	}

	public record Candidate(Long placeId, String placeName, String address) {
	}

	/** notice는 조회하지 못한 이유. 조회했으면 null. 일정에 넣을 수 있는 곳은 places뿐이다 */
	public record BookmarkResult(String notice, List<BookmarkedPlace> places, List<String> lodgingCandidates,
		List<String> outsideRegion) {
	}

	public record BookmarkedPlace(Long placeId, String placeName, CategoryCode category, String address, BigDecimal x,
		BigDecimal y, Integer courseDay) {
	}

	/** notice는 검색하지 못한 이유. 검색했으면 null */
	public record SearchResult(String notice, List<PlaceSummary> places) {
	}

	public record PlaceSummary(Long placeId, String placeName, String address, BigDecimal x, BigDecimal y,
		boolean bookmarked, int reviewCount, Map<String, Long> reviewChips, List<String> recentReviews) {
	}
}
