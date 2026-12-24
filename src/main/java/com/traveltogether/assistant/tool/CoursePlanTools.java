package com.traveltogether.assistant.tool;

import java.util.ArrayList;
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
		@ToolParam(description = "사용자가 북마크한 곳으로 짜 달라고 했을 때만 true. 북마크하지 않은 장소가 있으면 거절한다", required = false) Boolean onlyBookmarks,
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
		Set<Long> bookmarkedPlaces = bookmarks.stream()
			.map(GetBookmarksResponseDto::placeId)
			.collect(Collectors.toSet());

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
				if (onlyBookmarks && !bookmarkedPlaces.contains(planPlace.placeId())) {
					return ProposeResult.rejected(
						"장소 " + planPlace.placeId() + "는 북마크한 장소가 아닙니다. getBookmarks의 places에 있는 장소만 사용하세요.");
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

	/** message는 거절한 이유 또는 다음에 할 일 */
	public record ProposeResult(boolean shown, String message) {

		static ProposeResult rejected(String message) {
			return new ProposeResult(false, message);
		}
	}
}
