package com.traveltogether.place.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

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
}
