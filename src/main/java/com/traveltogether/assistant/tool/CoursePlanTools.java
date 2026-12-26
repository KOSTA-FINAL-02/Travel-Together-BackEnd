package com.traveltogether.assistant.tool;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import com.traveltogether.assistant.dto.response.CoursePlanResponseDto;
import com.traveltogether.course.dto.response.GetCoursePlaceInfoResponseDto;
import com.traveltogether.course.dto.response.GetCoursePlaceResponseDto;
import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.course.enums.CourseSection;
import com.traveltogether.course.service.CourseService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.place.dto.response.GetBookmarksResponseDto;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.enums.CategoryCode;
import com.traveltogether.place.service.BookmarkService;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.trip.service.TripService;

import lombok.RequiredArgsConstructor;

/** 일정을 제안하는 도구. 코스를 바꾸지 않고, 앱에 보여 줄 일정만 만든다 */
@Component
@RequiredArgsConstructor
public class CoursePlanTools {

	/** 코스 등록 API가 일차마다 받는 장소 수 */
	private static final int MAX_PLACES_PER_DAY = 10;

	private final TripService tripService;
	private final CourseService courseService;
	private final PlaceService placeService;
	private final BookmarkService bookmarkService;

	@Tool(description = "일차별 일정을 사용자에게 카드로 보여 준다. 사용자가 카드의 등록 버튼을 눌러야 코스에 담긴다. 일정을 짜 달라고 하면 반드시 이 도구로 전달한다")
	public ProposeResult proposeCourse(
		@ToolParam(description = "일차별 일정. 여행의 모든 일차를 한 번에 담는다") List<DayPlan> days,
		@ToolParam(description = "사용자가 특정 일차만 짜 달라고 했을 때만 true", required = false) Boolean onlyRequestedDays,
		@ToolParam(description = "사용자가 북마크한 곳으로 짜 달라고 했으면 true, 아니면 false. true면 getBookmarks의 places에 없는 장소를 거절한다") Boolean onlyBookmarks,
		ToolContext context) {

		return propose(days, Boolean.TRUE.equals(onlyRequestedDays), Boolean.TRUE.equals(onlyBookmarks), false,
			context);
	}

	/**
	 * isRestore는 저장해 둔 카드를 다시 만들 때만 true. 예전 일정이 사라지지 않게,
	 * 중복 장소와 북마크 여부는 새 제안에서만 검사한다
	 */
	private ProposeResult propose(List<DayPlan> days, boolean onlyRequestedDays, boolean onlyBookmarks,
		boolean isRestore, ToolContext context) {

		Long memberId = AssistantToolContext.memberId(context);
		Long tripId = AssistantToolContext.tripId(context);
		Long regionId = tripService.getTripDetail(memberId, tripId).regionId();
		if (regionId == null) {
			return ProposeResult.rejected("여행 지역이 아직 정해지지 않았습니다.");
		}
		if (days == null || days.isEmpty()) {
			return ProposeResult.rejected("일정이 비어 있습니다.");
		}

		Map<Integer, GetCourseResponseDto> courses = courseService.getCourses(tripId, memberId)
			.stream()
			.collect(Collectors.toMap(GetCourseResponseDto::day, Function.identity()));
		// 고칠 수 없는 실패라, 모델이 같은 일정으로 다시 부르지 않게 알린다
		if (courses.isEmpty()) {
			return ProposeResult.rejected("이 여행에는 일차 정보가 없어 일정을 보여 줄 수 없습니다. 다시 부르지 마세요. "
				+ "사용자에게 새 여행을 만들어야 한다고 안내하세요.");
		}

		List<GetBookmarksResponseDto> bookmarks = onlyBookmarks ? bookmarkService.getBookmarks(memberId, tripId)
			: List.of();
		Set<Long> usableBookmarks = onlyBookmarks ? getUsableBookmarks(bookmarks, courses.values(), regionId)
			: Set.of();

		List<CoursePlanResponseDto.Day> result = new ArrayList<>();
		Set<Integer> seenDays = new HashSet<>();
		Set<Long> seenPlaces = new HashSet<>();
		for (DayPlan plan : days) {
			GetCourseResponseDto course = courses.get(plan.day());
			if (course == null || !seenDays.add(plan.day())) {
				return ProposeResult.rejected(plan.day() + "일차는 없거나 두 번 들어 있습니다.");
			}
			List<PlanPlace> places = plan.places();
			if (places == null || places.isEmpty() || places.size() > MAX_PLACES_PER_DAY) {
				return ProposeResult.rejected(plan.day() + "일차의 장소 수가 맞지 않습니다. 하루 1~10곳입니다.");
			}

			List<CoursePlanResponseDto.Place> resolved = new ArrayList<>();
			for (PlanPlace planPlace : places) {
				if (onlyBookmarks && !usableBookmarks.contains(planPlace.placeId())) {
					return ProposeResult.rejected("장소 " + planPlace.placeId()
						+ "는 북마크 일정에 넣을 수 없습니다. getBookmarks의 places에 있는 장소만 사용하세요.");
				}
				Place place = findPlace(planPlace.placeId());
				if (place == null || place.getRegion() == null
					|| !Objects.equals(place.getRegion().getId(), regionId) || planPlace.section() == null) {
					return ProposeResult.rejected(
						"장소 " + planPlace.placeId() + "는 이 여행 지역의 장소가 아니거나 구간이 없습니다. searchPlaces가 돌려준 장소만 사용하세요.");
				}
				// 모델이 검색 결과 앞의 한 곳을 날마다 다시 고르는 일이 있다
				if (!seenPlaces.add(planPlace.placeId()) && !isRestore) {
					return ProposeResult.rejected(place.getPlaceName() + "(" + planPlace.placeId() + ")가 두 번 들어 있습니다. "
						+ (onlyBookmarks ? "한 곳은 빼세요."
						: "한 곳은 다른 장소로 바꾸세요. 식당은 다른 검색어나 nearPlaceId로 더 찾으세요."));
				}
				resolved.add(new CoursePlanResponseDto.Place(planPlace.placeId(), place.getPlaceName(),
					place.getAddress(), planPlace.section(), planPlace.reason()));
			}
			resolved.sort(Comparator.comparing(CoursePlanResponseDto.Place::section));
			result.add(new CoursePlanResponseDto.Day(course.courseId(), course.day(), course.date(), resolved));
		}
		// 모델이 첫날만 짜고 끝내는 일이 있어, 빠진 일차를 알려 주고 다시 받는다
		List<Integer> missingDays = courses.keySet().stream().filter(day -> !seenDays.contains(day)).sorted().toList();
		if (!onlyRequestedDays && !missingDays.isEmpty()) {
			String missing = missingDays.stream().map(day -> day + "일차").collect(Collectors.joining(", "));
			if (!onlyBookmarks) {
				return ProposeResult.rejected(missing
					+ " 일정이 빠졌습니다. 모든 일차를 담아 다시 부르세요. 사용자가 특정 일차만 원했다면 onlyRequestedDays를 true로 하세요.");
			}
			// 북마크가 모자라면 빈 일차를 두고, 남았으면 빈 일차에 나눠 담게 한다
			long unused = countUnusedBookmarks(bookmarks, seenPlaces, regionId);
			if (unused > 0) {
				return ProposeResult.rejected(missing + " 일정이 비었는데 쓰지 않은 북마크가 " + unused
					+ "곳 있습니다. 빈 일차에 나눠 담아 다시 부르세요. 사용자가 일부만 원했다면 onlyRequestedDays를 true로 하세요.");
			}
		}
		result.sort(Comparator.comparing(CoursePlanResponseDto.Day::day));

		AssistantToolContext.coursePlan(context).set(new CoursePlanResponseDto(result));
		return new ProposeResult(true, "일정 카드를 보여줬습니다. 코스에 등록하겠냐고 물으세요.");
	}

	/** 저장해 둔 도구 인자로 일정 카드를 다시 만든다. 지금은 보여 줄 수 없는 일정(장소 삭제 등)이면 null */
	public CoursePlanResponseDto restoreCoursePlan(Long memberId, Long tripId, List<DayPlan> days) {
		AtomicReference<CoursePlanResponseDto> plan = new AtomicReference<>();
		propose(days, true, false, true, new ToolContext(Map.of(AssistantToolContext.MEMBER_ID, memberId,
			AssistantToolContext.TRIP_ID, tripId, AssistantToolContext.COURSE_PLAN, plan)));
		return plan.get();
	}

	@Tool(description = "코스에 이미 담긴 장소의 방문 순서를 이동 거리가 짧게 정리해 일정 카드로 보여 준다. 장소마다 구간만 정해 주면 순서와 거리는 서버가 계산한다. 담긴 장소의 동선이나 순서를 정리해 달라고 할 때만 쓴다")
	public RouteResult proposeRoute(
		@ToolParam(description = "정리할 일차. 일차마다 getCourses에 있는 그 일차의 장소를 빠짐없이 담는다") List<RouteDay> days,
		ToolContext context) {

		Long memberId = AssistantToolContext.memberId(context);
		Long tripId = AssistantToolContext.tripId(context);
		Long regionId = tripService.getTripDetail(memberId, tripId).regionId();
		if (regionId == null) {
			return RouteResult.rejected("여행 지역이 아직 정해지지 않았습니다.");
		}
		if (days == null || days.isEmpty()) {
			return RouteResult.rejected("정리할 일차가 없습니다.");
		}

		Map<Integer, GetCourseResponseDto> courses = getCoursesByDay(memberId, tripId);
		List<DayPlan> routes = new ArrayList<>();
		List<String> notices = new ArrayList<>();
		Set<Integer> seenDays = new HashSet<>();
		boolean hasNewSection = false;
		for (RouteDay routeDay : days) {
			String dayName = routeDay.day() + "일차";
			GetCourseResponseDto course = courses.get(routeDay.day());
			if (course == null || !seenDays.add(routeDay.day())) {
				return RouteResult.rejected(dayName + "는 없거나 두 번 들어 있습니다.");
			}
			// 코스 등록 API가 받지 않는 일차는 빼고 나머지만 정리한다
			if (course.places().size() > MAX_PLACES_PER_DAY) {
				notices.add(dayName + "는 장소가 " + MAX_PLACES_PER_DAY + "곳이 넘어 정리할 수 없습니다.");
				continue;
			}
			if (course.places().stream().anyMatch(item -> !isInRegion(item.place().placeId(), regionId))) {
				notices.add(dayName + "는 여행 지역 밖의 장소가 있어 정리할 수 없습니다.");
				continue;
			}
			// 카드로 교체하면 카드에 없는 장소가 지워지므로, 빠진 장소가 있으면 받지 않는다
			if (!hasAllPlaces(routeDay, course)) {
				return RouteResult.rejected(dayName + "의 장소가 코스와 다르거나 구간이 없습니다. "
					+ "getCourses에 있는 그 일차의 장소를 빠짐없이, 구간과 함께 담아 다시 부르세요.");
			}

			List<RouteStop> route = findShortestRoute(toStops(routeDay, course));
			int before = getMeters(course.places().stream().map(GetCoursePlaceResponseDto::place).toList());
			int after = getMeters(route.stream().map(RouteStop::place).toList());
			if (after >= before) {
				notices.add(dayName + "는 지금 순서보다 짧아지지 않아 카드에 넣지 않았습니다.");
				continue;
			}
			notices.add(dayName + "는 직선거리 " + formatMeters(before) + "에서 " + formatMeters(after) + "로 줄었습니다.");
			hasNewSection |= route.stream().anyMatch(stop -> course.places().stream()
				.noneMatch(item -> item.place().placeId().equals(stop.place().placeId())
					&& item.section() == stop.section()));
			routes.add(new DayPlan(routeDay.day(), toPlanPlaces(route)));
		}
		if (routes.isEmpty()) {
			return RouteResult.rejected(String.join(" ", notices) + " 다시 부르지 말고 이유를 사용자에게 알리세요.");
		}

		CoursePlanResponseDto plan = restoreCoursePlan(memberId, tripId, routes);
		if (plan == null) {
			return RouteResult.rejected("그사이 여행이나 코스가 바뀌었습니다. getCourses부터 다시 조회하세요.");
		}
		AssistantToolContext.coursePlan(context).set(plan);
		// 앱의 카드는 장소와 구간만 코스와 비교해서, 순서만 바뀌면 등록 버튼을 보여 주지 않는다
		String guide = hasNewSection
			? "카드의 등록 버튼을 누르고 \"새 일정으로 교체\"를 고르면 적용되고, 장소에 연결된 지출은 그대로 남는다고 안내하세요. "
				+ "카드를 받은 뒤 그 일차에 추가한 장소는 지출이 연결되지 않았으면 교체할 때 지워지니, "
				+ "코스가 바뀌었으면 동선 정리를 다시 요청하라고도 알리세요."
			: "순서만 바뀌어 카드에 등록 버튼이 없습니다. \"코스에 있는 일정 보기\"를 눌러 코스 화면에서 카드 순서대로 옮기라고 안내하세요.";
		return new RouteResult(true, "일정 카드를 보여줬습니다. " + String.join(" ", notices) + " " + guide, routes);
	}

	/** 저장해 둔 동선 카드를 다시 만든다. 그 뒤로 일차의 장소가 바뀌었으면, 교체할 때 지워지는 장소가 생기지 않게 null */
	public CoursePlanResponseDto restoreRoute(Long memberId, Long tripId, List<DayPlan> days) {
		Map<Integer, GetCourseResponseDto> courses = getCoursesByDay(memberId, tripId);
		boolean isSame = days.stream().allMatch(day -> courses.containsKey(day.day())
			&& isSamePlaces(day.places().stream().map(PlanPlace::placeId).toList(), courses.get(day.day())));
		return isSame ? restoreCoursePlan(memberId, tripId, days) : null;
	}

	private Map<Integer, GetCourseResponseDto> getCoursesByDay(Long memberId, Long tripId) {
		return courseService.getCourses(tripId, memberId).stream()
			.collect(Collectors.toMap(GetCourseResponseDto::day, Function.identity()));
	}

	private boolean isInRegion(Long placeId, Long regionId) {
		Place place = findPlace(placeId);
		return place != null && place.getRegion() != null && Objects.equals(place.getRegion().getId(), regionId);
	}

	private boolean hasAllPlaces(RouteDay routeDay, GetCourseResponseDto course) {
		List<RoutePlace> places = routeDay.places();
		return places != null
			&& places.stream().allMatch(place -> place.placeId() != null && place.section() != null)
			&& isSamePlaces(places.stream().map(RoutePlace::placeId).toList(), course);
	}

	/** 순서와 관계없이 일차에 담긴 장소와 같은지. 같은 장소를 두 번 담았으면 두 번 있어야 한다 */
	private boolean isSamePlaces(List<Long> placeIds, GetCourseResponseDto course) {
		return placeIds.stream().sorted().toList()
			.equals(course.places().stream().map(item -> item.place().placeId()).sorted().toList());
	}

	/** 모델이 정한 구간 순서로 놓는다. 숙소는 구간의 마지막에 둔다 */
	private List<RouteStop> toStops(RouteDay routeDay, GetCourseResponseDto course) {
		Map<Long, GetCoursePlaceInfoResponseDto> places = course.places().stream()
			.map(GetCoursePlaceResponseDto::place)
			.collect(Collectors.toMap(GetCoursePlaceInfoResponseDto::placeId, Function.identity(), (a, b) -> a));
		return routeDay.places().stream()
			.map(item -> new RouteStop(places.get(item.placeId()), item.section()))
			.sorted(Comparator.comparing(RouteStop::section).thenComparing(RouteStop::isLodging))
			.toList();
	}

	/** 하루 전체의 직선거리가 가장 짧은 순서를 찾는다. 자리마다 구간은 그대로 두고 장소만 바꾼다 */
	private List<RouteStop> findShortestRoute(List<RouteStop> stops) {
		int[] best = new int[stops.size()];
		searchRoute(stops, new int[stops.size()], 0, 0, best, Integer.MAX_VALUE);
		List<RouteStop> route = new ArrayList<>();
		for (int slot = 0; slot < best.length; slot++) {
			route.add(new RouteStop(stops.get(best[slot]).place(), stops.get(slot).section()));
		}
		return route;
	}

	/**
	 * 앞자리부터 갈 수 있는 장소를 하나씩 넣어 보며 모든 순서를 비교한다(백트래킹). 찾아 둔 거리보다 짧아질 수 없으면 그만둔다.
	 * 가장 짧은 순서는 best에 담고 그 거리를 돌려준다
	 */
	private int searchRoute(List<RouteStop> stops, int[] order, int slot, int meters, int[] best, int bestMeters) {
		if (meters >= bestMeters) {
			return bestMeters;
		}
		if (slot == order.length) {
			System.arraycopy(order, 0, best, 0, order.length);
			return meters;
		}
		for (int index = 0; index < order.length; index++) {
			if (!canVisit(stops, order, slot, index)) {
				continue;
			}
			order[slot] = index;
			int next = slot == 0 ? 0
				: meters + getMeters(stops.get(order[slot - 1]).place(), stops.get(index).place());
			bestMeters = searchRoute(stops, order, slot + 1, next, best, bestMeters);
		}
		return bestMeters;
	}

	/** 식당과 숙소는 제자리에만 둔다. 나머지는 오전과 오후를 오갈 수 있고, 저녁 장소는 저녁 안에서만 바꾼다 */
	private boolean canVisit(List<RouteStop> stops, int[] order, int slot, int index) {
		for (int visited = 0; visited < slot; visited++) {
			if (order[visited] == index) {
				return false;
			}
		}
		if (stops.get(slot).isFixed() || stops.get(index).isFixed()) {
			return slot == index;
		}
		return (stops.get(slot).section() == CourseSection.DINNER)
			== (stops.get(index).section() == CourseSection.DINNER);
	}

	/** 카드의 장소 설명에는 앞 장소에서 오는 거리를 넣는다 */
	private List<PlanPlace> toPlanPlaces(List<RouteStop> route) {
		List<PlanPlace> places = new ArrayList<>();
		for (int i = 0; i < route.size(); i++) {
			RouteStop stop = route.get(i);
			String reason = i == 0 ? null
				: "앞 장소에서 직선거리 " + formatMeters(getMeters(route.get(i - 1).place(), stop.place()));
			places.add(new PlanPlace(stop.place().placeId(), stop.section(), reason));
		}
		return places;
	}

	private int getMeters(List<GetCoursePlaceInfoResponseDto> places) {
		int meters = 0;
		for (int i = 1; i < places.size(); i++) {
			meters += getMeters(places.get(i - 1), places.get(i));
		}
		return meters;
	}

	private int getMeters(GetCoursePlaceInfoResponseDto from, GetCoursePlaceInfoResponseDto to) {
		return PlaceTools.distanceMeters(from.x(), from.y(), to.x(), to.y());
	}

	private String formatMeters(int meters) {
		return meters < 1000 ? "약 " + meters + "m" : String.format("약 %.1fkm", meters / 1000.0);
	}

	/** 일정에 넣을 수 있는 북마크. getBookmarks의 places와 같이 여행 지역 밖의 장소와 코스에 담지 않은 숙소는 뺀다 */
	private Set<Long> getUsableBookmarks(List<GetBookmarksResponseDto> bookmarks,
		Collection<GetCourseResponseDto> courses, Long regionId) {

		Long lodgingId = placeService.getCategoryId(CategoryCode.LODGING);
		Set<Long> coursePlaces = courses.stream()
			.flatMap(course -> course.places().stream())
			.map(coursePlace -> coursePlace.place().placeId())
			.collect(Collectors.toSet());
		return bookmarks.stream()
			.filter(bookmark -> regionId.equals(bookmark.regionId()))
			.filter(bookmark -> !Objects.equals(bookmark.categoryId(), lodgingId)
				|| coursePlaces.contains(bookmark.placeId()))
			.map(GetBookmarksResponseDto::placeId)
			.collect(Collectors.toSet());
	}

	/** 일정에 넣을 수 있는데 넣지 않은 북마크 수. 여행 지역 밖의 장소와 숙소는 세지 않는다 */
	private long countUnusedBookmarks(List<GetBookmarksResponseDto> bookmarks, Set<Long> usedPlaces, Long regionId) {
		Long lodgingId = placeService.getCategoryId(CategoryCode.LODGING);
		return bookmarks.stream()
			.filter(bookmark -> regionId.equals(bookmark.regionId()))
			.filter(bookmark -> !Objects.equals(bookmark.categoryId(), lodgingId))
			.filter(bookmark -> !usedPlaces.contains(bookmark.placeId()))
			.count();
	}

	private Place findPlace(Long placeId) {
		if (placeId == null) {
			return null;
		}
		try {
			return placeService.getPlace(placeId);
		} catch (CustomException e) {
			return null;
		}
	}

	public record DayPlan(@ToolParam(description = "몇 일차인지. 1부터") int day, List<PlanPlace> places) {
	}

	public record PlanPlace(Long placeId, CourseSection section,
		@ToolParam(description = "카드에 보일 장소 설명 한 문장. 리뷰가 없다는 말은 쓰지 않는다") String reason) {
	}

	public record RouteDay(@ToolParam(description = "몇 일차인지. 1부터") int day, List<RoutePlace> places) {
	}

	public record RoutePlace(Long placeId, CourseSection section) {
	}

	/** message는 거절한 이유 또는 다음에 할 일, days는 카드에 담은 일정(대화를 다시 열 때 카드를 만드는 데도 쓴다) */
	public record RouteResult(boolean shown, String message, List<DayPlan> days) {

		static RouteResult rejected(String message) {
			return new RouteResult(false, message, List.of());
		}
	}

	private record RouteStop(GetCoursePlaceInfoResponseDto place, CourseSection section) {

		boolean isLodging() {
			return CategoryCode.LODGING.name().equals(place.categoryName());
		}

		boolean isFixed() {
			return isLodging() || CategoryCode.FOOD.name().equals(place.categoryName());
		}
	}

	/** message는 거절한 이유 또는 다음에 할 일 */
	public record ProposeResult(boolean shown, String message) {

		static ProposeResult rejected(String message) {
			return new ProposeResult(false, message);
		}
	}
}
