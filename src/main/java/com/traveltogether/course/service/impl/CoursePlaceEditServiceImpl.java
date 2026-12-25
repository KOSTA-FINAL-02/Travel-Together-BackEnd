package com.traveltogether.course.service.impl;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.course.dto.request.CreateCoursePlacesRequestDto;
import com.traveltogether.course.dto.request.CreateCoursePlanRequestDto;
import com.traveltogether.course.dto.request.UpdateCoursePlaceRequestDto;
import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.course.entity.Course;
import com.traveltogether.course.entity.CoursePlace;
import com.traveltogether.course.enums.CourseSection;
import com.traveltogether.course.event.CourseChangedEvent;
import com.traveltogether.course.repository.CoursePlaceRepository;
import com.traveltogether.course.repository.CourseRepository;
import com.traveltogether.course.service.CoursePlaceEditService;
import com.traveltogether.expense.service.ExpenseQueryService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.service.BookmarkService;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.trip.service.TripMemberService;
import com.traveltogether.trip.service.TripService;

import lombok.RequiredArgsConstructor;

/**
 * 일차의 장소를 바꾸는 동작(추가·삭제·옮기기). Controller만 부른다.
 * 지출 도메인이 부르는 조회(CoursePlaceService)와 나눠, 이 Service가 다른 도메인 Service를 불러도 순환 참조가 생기지 않게 한다.
 */
@Service
@RequiredArgsConstructor
public class CoursePlaceEditServiceImpl implements CoursePlaceEditService {

	/** 하루 일정에 담을 수 있는 장소 수 */
	private static final int MAX_PLACES_PER_COURSE = 20;

	/**
	 * 하루의 방문 순서(구간, 구간 안 번호). position은 구간마다 1부터라 구간을 먼저 비교한다.
	 * DB에 position UNIQUE가 없어 같은 번호가 있을 수 있으므로 id로 한 번 더 정렬해 매번 같은 결과를 낸다
	 */
	private static final Comparator<CoursePlace> POSITION_ORDER =
		Comparator.comparing(CoursePlace::getSection)
			.thenComparing(CoursePlace::getPosition)
			.thenComparing(CoursePlace::getId);

	private final CourseRepository courseRepository;
	private final CoursePlaceRepository coursePlaceRepository;
	private final TripMemberService tripMemberService;
	private final PlaceService placeService;
	private final BookmarkService bookmarkService;
	private final ExpenseQueryService expenseQueryService;
	private final TripService tripService;
	private final ApplicationEventPublisher eventPublisher;

	/**
	 * 일차에 장소 추가. 요청 순서대로 DINNER 맨 끝에 붙이고, 같은 장소도 한 줄 더 추가한다.
	 * 일차를 잠가서 같은 일차의 동시 추가는 한 요청씩 처리하고, version을 1 올린다.
	 * 없는 장소가 하나라도 있으면 예외로 전체가 롤백되어 아무것도 추가되지 않는다.
	 */
	@Override
	@Transactional
	public GetCourseResponseDto createCoursePlaces(Long tripId, Long courseId, Long memberId,
		CreateCoursePlacesRequestDto request) {
		Course course = getLockedCourse(tripId, courseId, memberId);

		// 잠근 뒤에 세야 동시 요청이 함께 상한을 넘지 않는다
		List<Long> placeIds = request.placeIds();
		if (course.getCoursePlaces().size() + placeIds.size() > MAX_PLACES_PER_COURSE) {
			throw new CustomException(ErrorCode.COURSE_PLACE_LIMIT_EXCEEDED);
		}

		// 요청 배열은 최대 10곳이라 PK 조회도 최대 10번이다. 같은 id는 다시 조회하지 않는다
		Map<Long, Place> places = new HashMap<>();
		for (Long placeId : placeIds) {
			places.computeIfAbsent(placeId, placeService::getPlace);
		}

		// 북마크는 id 순서로 넣는다. 같은 여행의 다른 일차에 [A, B]와 [B, A]가 동시에 오면 서로의 INSERT를 기다리는 교착 상태가 생긴다
		bookmarkService.createBookmarksIfAbsent(tripId, new TreeSet<>(placeIds));

		int position = getNextPosition(course, CourseSection.DINNER);
		for (Long placeId : placeIds) {
			course.addCoursePlace(CoursePlace.builder()
				.place(places.get(placeId))
				.section(CourseSection.DINNER)
				.position(position++)
				.build());
		}

		// 새 course_place_id를 응답에 싣기 위해 INSERT를 지금 실행한다
		courseRepository.flush();
		// 같은 영속 객체에 장소·카테고리를 한 번에 채워, 응답을 만들 때 장소마다 조회가 나가지 않게 한다
		courseRepository.findWithPlacesById(courseId);
		return publishChanged(tripId, GetCourseResponseDto.from(course));
	}

	/**
	 * 일차에서 장소 삭제. 지운 뒤 세 구간 모두 position을 1부터 빈칸 없이 다시 매긴다.
	 * 일차를 잠가서 같은 일차의 다른 동작과 한 요청씩 처리하고, version을 1 올린다.
	 * 지출이 연결된 장소는 지우지 않는다(COURSE_PLACE_HAS_EXPENSE). DB의 CASCADE로 결제자 확인 없이 지출·정산이 지워지는 것을 막고,
	 * 지출 행은 잠그지 않는다.
	 */
	@Override
	@Transactional
	public GetCourseResponseDto deleteCoursePlace(Long tripId, Long courseId, Long coursePlaceId, Long memberId) {
		Course course = getLockedCourse(tripId, courseId, memberId);
		// 장소·카테고리를 한 번에 채운다. 대상 찾기와 응답 만들기에 함께 쓴다
		courseRepository.findWithPlacesById(courseId);
		CoursePlace target = findCoursePlace(course, coursePlaceId);

		// 확인하는 동안 새 지출이 연결되지 않게 장소 행을 잠근다. 지출이 연결 중이면 그 트랜잭션이 끝날 때까지 기다린다
		coursePlaceRepository.findWithUpdateLockById(coursePlaceId);
		if (expenseQueryService.existsExpenseByCoursePlaceId(coursePlaceId)) {
			throw new CustomException(ErrorCode.COURSE_PLACE_HAS_EXPENSE);
		}

		course.removeCoursePlace(target);
		for (CourseSection section : CourseSection.values()) {
			assignPositions(section, getSortedPlaces(course, section, null));
		}
		return publishChanged(tripId, GetCourseResponseDto.from(course));
	}

	/**
	 * 같은 일차 안에서 장소 옮기기. 요청한 순번이 범위를 넘으면 맨 앞이나 맨 끝으로 맞춘다(clamp).
	 * 옮긴 뒤 세 구간 모두 position을 1부터 빈칸 없이 다시 매긴다. 메모(description)는 바꾸지 않는다.
	 * 일차를 잠가서 같은 일차의 다른 동작과 한 요청씩 처리하고, version을 1 올린다.
	 */
	@Override
	@Transactional
	public GetCourseResponseDto updateCoursePlace(Long tripId, Long courseId, Long coursePlaceId, Long memberId,
		UpdateCoursePlaceRequestDto request) {
		Course course = getLockedCourse(tripId, courseId, memberId);
		courseRepository.findWithPlacesById(courseId);
		CoursePlace target = findCoursePlace(course, coursePlaceId);

		CourseSection targetSection = request.section();
		List<CoursePlace> targetSectionPlaces = getSortedPlaces(course, targetSection, target);
		targetSectionPlaces.add(getInsertIndex(targetSectionPlaces, request.position()), target);
		assignPositions(targetSection, targetSectionPlaces);

		// 원래 구간을 포함한 나머지 구간도 빈칸 없이 맞춘다. 번호가 그대로인 줄은 UPDATE가 나가지 않는다
		for (CourseSection section : CourseSection.values()) {
			if (section != targetSection) {
				assignPositions(section, getSortedPlaces(course, section, null));
			}
		}
		return publishChanged(tripId, GetCourseResponseDto.from(course));
	}

	/**
	 * 여러 일차에 구간을 정해 장소 추가 또는 교체. 요청에 없는 일차는 건드리지 않는다.
	 * 카드를 만든 뒤 여행 날짜나 지역이 바뀌었으면 아무것도 담지 않는다(COURSE_PLAN_OUTDATED).
	 * 일차를 모두 course_id 순서(여행 날짜 수정과 같은 순서)로 먼저 잠그고 북마크를 한 번에 id 순서로 넣어,
	 * 동시 요청끼리 교착 상태가 생기지 않게 한다.
	 */
	@Override
	@Transactional
	public List<GetCourseResponseDto> createCoursePlan(Long tripId, Long memberId,
		CreateCoursePlanRequestDto request) {
		Map<Long, List<CreateCoursePlanRequestDto.Place>> requested = new TreeMap<>();
		Map<Long, LocalDate> confirmedDates = new HashMap<>();
		for (CreateCoursePlanRequestDto.Day day : request.days()) {
			confirmedDates.put(day.courseId(), day.date());
			requested.computeIfAbsent(day.courseId(), id -> new ArrayList<>()).addAll(day.places());
		}

		// 멤버를 확인하고 일차를 course_id 순서로 하나씩 잠근다. 잠금을 모두 얻은 뒤 멤버를 다시 확인한다(아래)
		checkActiveMember(tripId, memberId);
		Map<Long, Course> courses = new LinkedHashMap<>();
		for (Map.Entry<Long, List<CreateCoursePlanRequestDto.Place>> entry : requested.entrySet()) {
			Course course = lockCourse(tripId, entry.getKey());
			if (!Objects.equals(course.getDate(), confirmedDates.get(entry.getKey()))) {
				throw new CustomException(ErrorCode.COURSE_PLAN_OUTDATED);
			}
			courses.put(entry.getKey(), course);
		}

		Map<Long, Place> places = new HashMap<>();
		requested.values().forEach(items -> items.forEach(
			item -> places.computeIfAbsent(item.placeId(), placeService::getPlace)));
		// 일차를 잠근 뒤에 여행을 잠근다
		Long regionId = tripService.getRegionIdForUpdateCheck(tripId);
		if (places.values().stream()
			.anyMatch(place -> place.getRegion() == null || !Objects.equals(place.getRegion().getId(), regionId))) {
			throw new CustomException(ErrorCode.COURSE_PLAN_OUTDATED);
		}
		// 잠금을 기다리는 사이 탈퇴·강퇴가 커밋됐으면 바꾸기 전에 거절한다
		checkActiveMember(tripId, memberId);
		bookmarkService.createBookmarksIfAbsent(tripId, new TreeSet<>(places.keySet()));

		if (Boolean.TRUE.equals(request.replace())) {
			replacePlaces(courses, requested, places);
		} else {
			requested.forEach((courseId, items) -> appendPlaces(courses.get(courseId), items, places));
		}

		courseRepository.flush();
		List<GetCourseResponseDto> responses = courses.values().stream()
			.map(course -> {
				courseRepository.findWithPlacesById(course.getId());
				return GetCourseResponseDto.from(course);
			})
			.toList();
		eventPublisher.publishEvent(CourseChangedEvent.of(tripId, responses));
		return responses;
	}

	/** 구간 끝에 붙인다. 일차에 이미 담긴 장소는 건너뛴다 */
	private void appendPlaces(Course course, List<CreateCoursePlanRequestDto.Place> items, Map<Long, Place> places) {
		Set<Long> registered = course.getCoursePlaces().stream()
			.map(coursePlace -> coursePlace.getPlace().getId())
			.collect(Collectors.toSet());
		List<CreateCoursePlanRequestDto.Place> added = items.stream()
			.filter(item -> !registered.contains(item.placeId()))
			.toList();
		checkPlaceLimit(course.getCoursePlaces().size() + added.size());
		for (CreateCoursePlanRequestDto.Place item : added) {
			course.addCoursePlace(CoursePlace.builder()
				.place(places.get(item.placeId()))
				.section(item.section())
				.position(getNextPosition(course, item.section()))
				.build());
		}
	}

	/**
	 * 요청한 일차를 새 일정으로 바꾼다. 새 일정에도 있는 장소는 그 줄을 옮겨 써서 메모와 지출 연결을 남긴다.
	 * 새 일정에 없는 장소는 지운다. 지출이 연결된 장소는 지우지 않고 구간의 새 장소 뒤에 둔다.
	 */
	private void replacePlaces(Map<Long, Course> courses,
		Map<Long, List<CreateCoursePlanRequestDto.Place>> requested, Map<Long, Place> places) {
		// 일차마다 새 일정 순서대로 다시 쓸 줄(새로 담을 자리는 null)
		Map<Long, List<CoursePlace>> reused = new HashMap<>();
		// 잠그는 순서를 맞추려고 id 순서로 모은다
		Map<Long, CoursePlace> leftovers = new TreeMap<>();
		requested.forEach((courseId, items) -> {
			List<CoursePlace> remaining = new ArrayList<>(courses.get(courseId).getCoursePlaces());
			remaining.sort(POSITION_ORDER);
			List<CoursePlace> matched = new ArrayList<>();
			for (CreateCoursePlanRequestDto.Place item : items) {
				CoursePlace found = remaining.stream()
					.filter(coursePlace -> Objects.equals(coursePlace.getPlace().getId(), item.placeId()))
					.findFirst()
					.orElse(null);
				remaining.remove(found);
				matched.add(found);
			}
			reused.put(courseId, matched);
			remaining.forEach(coursePlace -> leftovers.put(coursePlace.getId(), coursePlace));
		});

		// 장소 삭제와 같이, 행을 잠근 뒤 지출을 확인한다. 바꾸기 전에 모두 확인한다
		List<CoursePlace> removed = new ArrayList<>();
		leftovers.forEach((coursePlaceId, coursePlace) -> {
			coursePlaceRepository.findWithUpdateLockById(coursePlaceId);
			if (!expenseQueryService.existsExpenseByCoursePlaceId(coursePlaceId)) {
				removed.add(coursePlace);
			}
		});

		requested.forEach((courseId, items) -> {
			Course course = courses.get(courseId);
			removed.stream()
				.filter(coursePlace -> course.getCoursePlaces().contains(coursePlace))
				.toList()
				.forEach(course::removeCoursePlace);
			List<CoursePlace> matched = reused.get(courseId);
			// 새 일정에 없지만 지출 때문에 남은 줄
			List<CoursePlace> kept = course.getCoursePlaces().stream()
				.filter(coursePlace -> !matched.contains(coursePlace))
				.sorted(POSITION_ORDER)
				.toList();
			checkPlaceLimit(kept.size() + items.size());

			Map<CourseSection, Integer> positions = new EnumMap<>(CourseSection.class);
			for (int i = 0; i < items.size(); i++) {
				CreateCoursePlanRequestDto.Place item = items.get(i);
				int position = positions.merge(item.section(), 1, Integer::sum);
				CoursePlace existing = matched.get(i);
				if (existing != null) {
					existing.move(item.section(), position);
				} else {
					course.addCoursePlace(CoursePlace.builder()
						.place(places.get(item.placeId()))
						.section(item.section())
						.position(position)
						.build());
				}
			}
			kept.forEach(coursePlace -> coursePlace.move(coursePlace.getSection(),
				positions.merge(coursePlace.getSection(), 1, Integer::sum)));
		});
	}

	private void checkPlaceLimit(int placeCount) {
		if (placeCount > MAX_PLACES_PER_COURSE) {
			throw new CustomException(ErrorCode.COURSE_PLACE_LIMIT_EXCEEDED);
		}
	}

	/**
	 * 바뀐 일차를 이벤트로 남기고 그대로 돌려준다. 커밋된 뒤에만 같은 여행의 코스방으로 나간다.
	 * HTTP 응답과 같은 객체라 version이 같아, 동작한 사람의 앱은 받은 메시지를 이미 가진 것으로 보고 무시한다
	 */
	private GetCourseResponseDto publishChanged(Long tripId, GetCourseResponseDto course) {
		eventPublisher.publishEvent(CourseChangedEvent.of(tripId, course));
		return course;
	}

	/**
	 * 여행 멤버인지 확인하고 일차를 잠근 뒤, 멤버인지 한 번 더 확인한다. 잠글 때 version이 1 오른다.
	 * 일차 하나의 장소를 바꾸는 동작(추가·삭제·옮기기)은 모두 이것으로 시작해 같은 순서(멤버 확인 → 일차 잠금)로 잠근다.
	 * 다른 요청이 그 일차를 잡고 있어 기다리는 사이 탈퇴·강퇴가 커밋되면, 잠금을 얻은 뒤의 확인(READ COMMITTED)이 그것을 보고 거절한다.
	 * 마지막 확인 뒤 커밋 전에 철회되는 경우까지 막으려면 멤버 행 잠금이 필요하다(팀 안건)
	 */
	private Course getLockedCourse(Long tripId, Long courseId, Long memberId) {
		checkActiveMember(tripId, memberId);
		Course course = lockCourse(tripId, courseId);
		checkActiveMember(tripId, memberId);
		return course;
	}

	/**
	 * 여행의 현재 멤버가 아니면 FORBIDDEN. 일차의 장소를 바꾸는 동작은 일차를 잠그기 전과, 잠금을 모두 얻은 뒤
	 * 바꾸기 전에 부른다. 앞의 확인은 멤버가 아닌 요청을 잠금 없이 빨리 거절하고, 뒤의 확인은 잠금을 기다리는 사이의 철회를 잡는다
	 */
	private void checkActiveMember(Long tripId, Long memberId) {
		tripMemberService.getActiveTripMember(tripId, memberId);
	}

	/** 여행에 속한 일차를 잠근다(version +1). 없거나 다른 여행의 일차면 COURSE_NOT_FOUND */
	private Course lockCourse(Long tripId, Long courseId) {
		return courseRepository.findWithLockByIdAndTripId(courseId, tripId)
			.orElseThrow(() -> new CustomException(ErrorCode.COURSE_NOT_FOUND));
	}

	/**
	 * 잠근 일차의 장소 목록에서 찾는다. 없거나 다른 일차·여행의 장소면 COURSE_PLACE_NOT_FOUND(둘을 구분하지 않는다).
	 * Long은 ==로 비교하면 -128~127 밖에서 같은 값도 다르게 보이므로 Objects.equals로 비교한다.
	 */
	private CoursePlace findCoursePlace(Course course, Long coursePlaceId) {
		return course.getCoursePlaces().stream()
			.filter(coursePlace -> Objects.equals(coursePlace.getId(), coursePlaceId))
			.findFirst()
			.orElseThrow(() -> new CustomException(ErrorCode.COURSE_PLACE_NOT_FOUND));
	}

	/**
	 * 그 구간의 장소를 순서대로 담은 수정 가능한 목록. excluded는 뺀다(옮길 장소, 없으면 null)
	 */
	private List<CoursePlace> getSortedPlaces(Course course, CourseSection section, CoursePlace excluded) {
		return course.getCoursePlaces().stream()
			.filter(coursePlace -> coursePlace.getSection() == section && coursePlace != excluded)
			.sorted(POSITION_ORDER)
			.collect(Collectors.toCollection(ArrayList::new));
	}

	/**
	 * 요청한 순번(1부터)을 목록에 넣을 위치(0부터)로 바꾼다. 1보다 작으면 맨 앞, 맨 끝보다 크면 맨 끝.
	 * 옮길 장소를 뺀 목록이라 같은 구간이든 다른 구간이든 맨 끝은 "목록 크기 + 1"번째다.
	 * 옮기기 방식을 이웃 기준으로 바꾸면(2-8) 이 계산만 바꾼다.
	 */
	private int getInsertIndex(List<CoursePlace> sectionPlaces, int requestedPosition) {
		return Math.clamp(requestedPosition, 1, sectionPlaces.size() + 1) - 1;
	}

	/**
	 * 목록 순서대로 position을 1부터 매긴다
	 */
	private void assignPositions(CourseSection section, List<CoursePlace> sectionPlaces) {
		for (int i = 0; i < sectionPlaces.size(); i++) {
			sectionPlaces.get(i).move(section, i + 1);
		}
	}

	/**
	 * 그 구간의 마지막 position + 1. 구간이 비어 있으면 1
	 */
	private int getNextPosition(Course course, CourseSection section) {
		return course.getCoursePlaces().stream()
			.filter(coursePlace -> coursePlace.getSection() == section)
			.mapToInt(CoursePlace::getPosition)
			.max()
			.orElse(0) + 1;
	}
}
