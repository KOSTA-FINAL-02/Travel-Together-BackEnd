package com.traveltogether.place.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.place.client.TourDetailClient;
import com.traveltogether.place.dto.response.GetPlaceResponseDto;
import com.traveltogether.place.entity.Category;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.enums.CategoryCode;
import com.traveltogether.place.enums.PlaceSource;
import com.traveltogether.place.repository.BookmarkRepository;
import com.traveltogether.place.repository.PlaceRepository;
import com.traveltogether.trip.service.TripService;

/** 장소 상세 조회 테스트 */
class PlaceServiceImplTest {

	private final PlaceRepository placeRepository = mock(PlaceRepository.class);
	private final TourDetailClient tourDetailClient = mock(TourDetailClient.class);
	private PlaceServiceImpl placeService;

	@BeforeEach
	void setUp() {
		placeService = new PlaceServiceImpl(tourDetailClient, placeRepository,
			mock(BookmarkRepository.class), mock(TripService.class));
	}

	private Place place(long id, PlaceSource source, String sourceId, CategoryCode code) {
		Category category = mock(Category.class);
		when(category.getId()).thenReturn(6L);
		when(category.getCode()).thenReturn(code);
		Place place = mock(Place.class);
		when(place.getId()).thenReturn(id);
		when(place.getPlaceName()).thenReturn("용문산 토속음식마을");
		when(place.getX()).thenReturn(new BigDecimal("127.58"));
		when(place.getY()).thenReturn(new BigDecimal("37.54"));
		when(place.getSource()).thenReturn(source);
		when(place.getSourceId()).thenReturn(sourceId);
		when(place.getCategory()).thenReturn(category);
		when(placeRepository.findWithCategoryAndRegionById(id)).thenReturn(Optional.of(place));
		return place;
	}

	/** TOUR 장소는 소개글과 소개 정보를 합쳐 내려주고, 카테고리에 맞는 contentTypeId로 부른다 */
	@Test
	void getTourPlaceDetailTest() {
		place(1L, PlaceSource.TOUR, "1608666", CategoryCode.FOOD);
		when(tourDetailClient.fetchOverview("1608666")).thenReturn("소개글");
		when(tourDetailClient.fetchIntro("1608666", "39"))
			.thenReturn(Map.of("opentimefood", "10:00~19:00", "restdatefood", "매주 화요일", "firstmenu", "정식"));

		GetPlaceResponseDto result = placeService.getPlaceDetail(1L);

		assertThat(result.placeName()).isEqualTo("용문산 토속음식마을");
		assertThat(result.placeDetail().overview()).isEqualTo("소개글");
		assertThat(result.placeDetail().openTime()).isEqualTo("10:00~19:00");
		assertThat(result.placeDetail().restDate()).isEqualTo("매주 화요일");
		assertThat(result.placeDetail().extras()).hasSize(1);
	}

	/** VWORLD 장소는 TourAPI를 부르지 않고 실시간 정보가 null이다 */
	@Test
	void getVworldPlaceDetailTest() {
		place(2L, PlaceSource.VWORLD, "abc", CategoryCode.TOUR);

		GetPlaceResponseDto result = placeService.getPlaceDetail(2L);

		assertThat(result.placeDetail()).isNull();
		verifyNoInteractions(tourDetailClient);
	}

	/** 한쪽 호출이 실패해도 받은 쪽은 내려준다 */
	@Test
	void getPlaceDetailPartialFailureTest() {
		place(3L, PlaceSource.TOUR, "100", CategoryCode.TOUR);
		when(tourDetailClient.fetchOverview("100")).thenThrow(new IllegalStateException("timeout"));
		when(tourDetailClient.fetchIntro("100", "12")).thenReturn(Map.of("restdate", "연중무휴"));

		GetPlaceResponseDto result = placeService.getPlaceDetail(3L);

		assertThat(result.placeDetail().overview()).isNull();
		assertThat(result.placeDetail().restDate()).isEqualTo("연중무휴");

		// 부분 결과는 캐시하지 않아 다음 요청에서 실패한 쪽을 다시 부른다
		doReturn("소개글").when(tourDetailClient).fetchOverview("100");
		GetPlaceResponseDto retried = placeService.getPlaceDetail(3L);

		assertThat(retried.placeDetail().overview()).isEqualTo("소개글");
		assertThat(retried.placeDetail().restDate()).isEqualTo("연중무휴");
	}

	/** 완전한 캐시 항목은 이후 한쪽이 실패하는 조회로 바뀌지 않는다 */
	@Test
	void completeCacheIsKeptTest() {
		place(8L, PlaceSource.TOUR, "600", CategoryCode.FOOD);
		when(tourDetailClient.fetchOverview("600")).thenReturn("소개글");
		when(tourDetailClient.fetchIntro("600", "39")).thenReturn(Map.of("firstmenu", "정식"));
		placeService.getPlaceDetail(8L);

		// 이후 TourAPI가 실패해도 캐시된 완전한 항목이 그대로 나간다
		doThrow(new IllegalStateException("down")).when(tourDetailClient).fetchOverview("600");
		GetPlaceResponseDto result = placeService.getPlaceDetail(8L);

		assertThat(result.placeDetail().overview()).isEqualTo("소개글");
		verify(tourDetailClient, times(1)).fetchOverview("600");
	}

	/** 항목이 없는 응답(null)은 '받았지만 없음'이라 캐시한다 */
	@Test
	void emptyIntroIsCachedTest() {
		place(9L, PlaceSource.TOUR, "700", CategoryCode.LODGING);
		when(tourDetailClient.fetchOverview("700")).thenReturn("소개글");
		when(tourDetailClient.fetchIntro("700", "32")).thenReturn(null);

		placeService.getPlaceDetail(9L);
		placeService.getPlaceDetail(9L);

		verify(tourDetailClient, times(1)).fetchOverview("700");
	}

	/** 둘 다 실패하면 기본 정보만 내려주고, 캐시하지 않아 다음 요청에서 다시 부른다 */
	@Test
	void getPlaceDetailAllFailureTest() {
		place(4L, PlaceSource.TOUR, "200", CategoryCode.SHOP);
		when(tourDetailClient.fetchOverview("200")).thenThrow(new IllegalStateException("down"));
		when(tourDetailClient.fetchIntro("200", "38")).thenThrow(new IllegalStateException("down"));

		assertThat(placeService.getPlaceDetail(4L).placeDetail()).isNull();
		assertThat(placeService.getPlaceDetail(4L).placeDetail()).isNull();

		verify(tourDetailClient, times(2)).fetchOverview("200");
	}

	/** 한 번 받은 상세 정보는 캐시되어 다시 부르지 않는다 */
	@Test
	void getPlaceDetailCacheTest() {
		place(5L, PlaceSource.TOUR, "300", CategoryCode.CAFE);
		when(tourDetailClient.fetchOverview("300")).thenReturn("소개글");
		when(tourDetailClient.fetchIntro("300", "39")).thenReturn(Map.of("firstmenu", "아메리카노"));

		placeService.getPlaceDetail(5L);
		GetPlaceResponseDto second = placeService.getPlaceDetail(5L);

		assertThat(second.placeDetail().overview()).isEqualTo("소개글");
		verify(tourDetailClient, times(1)).fetchOverview("300");
		verify(tourDetailClient, times(1)).fetchIntro("300", "39");
	}

	/** 없는 장소는 PLACE_NOT_FOUND */
	@Test
	void getPlaceDetailNotFoundTest() {
		when(placeRepository.findWithCategoryAndRegionById(99L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> placeService.getPlaceDetail(99L))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PLACE_NOT_FOUND));
		verify(tourDetailClient, never()).fetchOverview("99");
	}

	/** 같은 장소를 동시에 조회해도 TourAPI는 한 번씩만 부른다 */
	@Test
	void getPlaceDetailConcurrentTest() throws Exception {
		place(6L, PlaceSource.TOUR, "400", CategoryCode.FOOD);
		CountDownLatch started = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		when(tourDetailClient.fetchOverview("400")).thenAnswer(invocation -> {
			started.countDown();
			release.await(5, TimeUnit.SECONDS);
			return "소개글";
		});
		when(tourDetailClient.fetchIntro("400", "39")).thenReturn(Map.of("firstmenu", "정식"));

		ExecutorService executor = Executors.newFixedThreadPool(5);
		try {
			Future<GetPlaceResponseDto> first = executor.submit(() -> placeService.getPlaceDetail(6L));
			// 첫 요청이 TourAPI를 부르는 중일 때 나머지가 들어온다
			assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
			List<Future<GetPlaceResponseDto>> others = List.of(
				executor.submit(() -> placeService.getPlaceDetail(6L)),
				executor.submit(() -> placeService.getPlaceDetail(6L)),
				executor.submit(() -> placeService.getPlaceDetail(6L)));
			Thread.sleep(300);
			release.countDown();

			assertThat(first.get(5, TimeUnit.SECONDS).placeDetail().overview()).isEqualTo("소개글");
			for (Future<GetPlaceResponseDto> other : others) {
				assertThat(other.get(5, TimeUnit.SECONDS).placeDetail().overview()).isEqualTo("소개글");
			}
		} finally {
			executor.shutdownNow();
		}

		verify(tourDetailClient, times(1)).fetchOverview("400");
		verify(tourDetailClient, times(1)).fetchIntro("400", "39");
	}

	/** TourAPI가 오래 걸려도 제한 시간 뒤에는 기본 정보만 내려준다 */
	@Test
	void getPlaceDetailTimeoutTest() {
		place(7L, PlaceSource.TOUR, "500", CategoryCode.TOUR);
		when(tourDetailClient.fetchOverview("500")).thenAnswer(invocation -> {
			Thread.sleep(60_000);
			return "소개글";
		});
		when(tourDetailClient.fetchIntro("500", "12")).thenAnswer(invocation -> {
			Thread.sleep(60_000);
			return Map.of("restdate", "연중무휴");
		});

		long startedAt = System.nanoTime();
		GetPlaceResponseDto result = placeService.getPlaceDetail(7L);
		long elapsedSeconds = TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - startedAt);

		assertThat(result.placeDetail()).isNull();
		assertThat(elapsedSeconds).isLessThan(15);
		placeService.shutdownDetailExecutor();
	}

	/** 캐시 뒤에 카테고리가 바뀌면(재분류) 이전 분류의 캐시를 쓰지 않고 새로 받는다 */
	@Test
	void recategorizedPlaceIgnoresCacheTest() {
		place(10L, PlaceSource.TOUR, "800", CategoryCode.SHOP);
		when(tourDetailClient.fetchOverview("800")).thenReturn("소개글");
		when(tourDetailClient.fetchIntro("800", "38")).thenReturn(Map.of("opentime", "09:00~18:00"));
		assertThat(placeService.getPlaceDetail(10L).placeDetail().openTime()).isEqualTo("09:00~18:00");

		// 같은 장소가 레저로 재분류되었다
		place(10L, PlaceSource.TOUR, "800", CategoryCode.LEISURE);
		when(tourDetailClient.fetchIntro("800", "28")).thenReturn(Map.of("usetimeleports", "10:00~17:00"));
		GetPlaceResponseDto result = placeService.getPlaceDetail(10L);

		assertThat(result.placeDetail().openTime()).isEqualTo("10:00~17:00");
		verify(tourDetailClient, times(1)).fetchIntro("800", "38");
		verify(tourDetailClient, times(1)).fetchIntro("800", "28");
	}
}
