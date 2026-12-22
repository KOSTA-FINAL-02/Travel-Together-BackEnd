package com.traveltogether.place.service.impl;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.place.client.TourDetailClient;
import com.traveltogether.place.dto.response.GetPlaceDetailResponseDto;
import com.traveltogether.place.dto.response.GetPlaceResponseDto;
import com.traveltogether.place.dto.response.GetPlacesResponseDto;
import com.traveltogether.place.dto.response.GetTripPlacesResponseDto;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.enums.CategoryCode;
import com.traveltogether.place.enums.PlaceSource;
import com.traveltogether.place.repository.BookmarkRepository;
import com.traveltogether.place.repository.PlaceRepository;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.trip.service.TripService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import jakarta.annotation.PreDestroy;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PlaceServiceImpl implements PlaceService {
    // TourAPI 일일 호출 한도(1,000회)를 아끼려고 한 번 받은 상세 정보를 하루 동안 재사용한다
    private static final Duration DETAIL_CACHE_TTL = Duration.ofDays(1);
    private static final int DETAIL_CACHE_MAX_SIZE = 5000;
    // TourAPI 호출 전용 스레드 풀. 대기열이 차면 새 작업은 거절하고 기본 정보만 내려준다
    private static final int DETAIL_THREAD_COUNT = 8;
    private static final int DETAIL_QUEUE_SIZE = 50;
    // 대기열에서 기다린 시간까지 합쳐 이 시간 안에 못 받으면 포기한다 (HTTP 읽기 제한 5초보다 조금 길게)
    private static final long DETAIL_WAIT_SECONDS = 7;

    private final ExecutorService detailExecutor = newDetailExecutor();

    private final Map<Long, CachedDetail> detailCache = new ConcurrentHashMap<>();
    // 같은 장소를 동시에 조회해도 TourAPI는 한 번만 부르도록, 진행 중인 조회를 장소별로 공유한다
    private final Map<Long, CompletableFuture<GetPlaceDetailResponseDto>> inFlightDetails =
        new ConcurrentHashMap<>();
    private final TourDetailClient tourDetailClient;

    private final PlaceRepository placeRepository;
    private final BookmarkRepository bookmarkRepository;
    private final TripService tripService;

    /**
     * 장소 목록 조회 (홈)
     */
    @Override
    @Transactional(readOnly = true)
    public List<GetPlacesResponseDto> getPlaces(Long regionId, Long categoryId, String keyword,
        Pageable pageable) {
        return findPlaces(regionId, categoryId, keyword, pageable).stream()
            .map(GetPlacesResponseDto::from)
            .toList();
    }

    /**
     * 여행 안에서 장소 목록 조회 (북마크 여부 포함)
     */
    @Override
    @Transactional(readOnly = true)
    public List<GetTripPlacesResponseDto> getTripPlaces(Long memberId, Long tripId, Long regionId,
        Long categoryId, String keyword, Pageable pageable) {
        // 여행 멤버 확인
        tripService.validateTripMember(memberId, tripId);

        // 장소 조회
        List<Place> places = findPlaces(regionId, categoryId, keyword, pageable);
        if (places.isEmpty()) {
            return List.of();
        }

        return toTripPlaces(tripId, places);
    }

    @Override
    @Transactional(readOnly = true)
    public List<GetTripPlacesResponseDto> getNearbyTripPlaces(Long memberId, Long tripId, Long regionId,
        Long categoryId, String keyword, Long nearPlaceId, int size) {
        tripService.validateTripMember(memberId, tripId);
        Place near = getPlace(nearPlaceId);
        String pattern = (keyword == null || keyword.isBlank()) ? null : "%" + keyword.trim() + "%";
        List<Place> places = placeRepository.findNearbyPlaces(regionId, categoryId, pattern, nearPlaceId,
            near.getX(), near.getY(), PageRequest.of(0, size));
        return places.isEmpty() ? List.of() : toTripPlaces(tripId, places);
    }

    @Override
    @Transactional(readOnly = true)
    public List<GetTripPlacesResponseDto> getTripPlacesNearPoints(Long memberId, Long tripId, Long regionId,
        Long categoryId, List<String> keywords, List<Point> points, Collection<Long> excludedPlaceIds, int size) {
        tripService.validateTripMember(memberId, tripId);
        // 글자와 숫자만 남겨 정규식 기호가 섞이지 않게 한다
        String pattern = keywords.stream()
            .map(keyword -> keyword.replaceAll("[^\\p{L}\\p{N}]", ""))
            .filter(keyword -> !keyword.isEmpty())
            .collect(Collectors.joining("|"));
        String xs = points.stream().map(point -> point.x().toPlainString()).collect(Collectors.joining(","));
        String ys = points.stream().map(point -> point.y().toPlainString()).collect(Collectors.joining(","));
        List<Place> places = placeRepository.findPlacesNearPoints(regionId, categoryId,
            pattern.isEmpty() ? null : pattern, excludedPlaceIds, xs, ys, size);
        return places.isEmpty() ? List.of() : toTripPlaces(tripId, places);
    }

    @Override
    @Transactional(readOnly = true)
    public List<GetTripPlacesResponseDto> getTripPlacesByName(Long memberId, Long tripId, Long regionId,
        Long categoryId, String name, int size) {
        tripService.validateTripMember(memberId, tripId);
        List<Place> places = placeRepository.findPlacesByName(regionId, categoryId,
            "%" + name.replace(" ", "") + "%", PageRequest.of(0, size));
        return places.isEmpty() ? List.of() : toTripPlaces(tripId, places);
    }

    /** 이 여행에서 북마크한 장소를 한 번에 조회해 표시한다 */
    private List<GetTripPlacesResponseDto> toTripPlaces(Long tripId, List<Place> places) {
        List<Long> placeIds = places.stream().map(Place::getId).toList();
        Set<Long> bookmarkedPlaceIds = bookmarkRepository.findBookmarkedPlaceIds(tripId, placeIds);

        return places.stream()
            .map(place -> GetTripPlacesResponseDto.from(place, bookmarkedPlaceIds.contains(place.getId())))
            .toList();
    }

    /**
     * 조건에 맞는 장소 조회 (공통)
     */
    private List<Place> findPlaces(Long regionId, Long categoryId, String keyword, Pageable pageable) {
        // 검색어가 비어 있으면 조건 제외, 있으면 부분 일치 패턴으로
        String pattern = (keyword == null || keyword.isBlank()) ? null : "%" + keyword.trim() + "%";

        Pageable stablePageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                                                 pageable.getSort().and(Sort.by("id"))); // 프론트가 보낸 정렬
        return placeRepository.findPlaces(regionId, categoryId, pattern, stablePageable).getContent();
    }

    /**
     * 장소 id로 단건 조회
     *
     * @param placeId
     */
    @Override
    @Transactional(readOnly = true)
    public Place getPlace(Long placeId) {
        return placeRepository.findById(placeId).orElseThrow(() -> new CustomException(ErrorCode.PLACE_NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public Long getCategoryId(CategoryCode code) {
        return placeRepository.findCategoryId(code).orElse(null);
    }

    /**
     * 장소 상세 조회 - TOUR 장소는 TourAPI에서 실시간 정보를 함께 가져온다
     * 외부 호출 동안 DB 연결을 잡고 있지 않도록 트랜잭션을 걸지 않는다 (조회는 fetch join으로 한 번에 끝낸다)
     */
    @Override
    public GetPlaceResponseDto getPlaceDetail(Long placeId) {
        Place place = placeRepository.findWithCategoryAndRegionById(placeId)
            .orElseThrow(() -> new CustomException(ErrorCode.PLACE_NOT_FOUND));
        return GetPlaceResponseDto.of(place, findPlaceDetail(place));
    }

    /**
     * 실시간 정보 조회. VWORLD 장소이거나 TourAPI를 부르지 못하면 null (기본 정보만 내려간다)
     */
    private GetPlaceDetailResponseDto findPlaceDetail(Place place) {
        if (place.getSource() != PlaceSource.TOUR || place.getSourceId() == null) {
            return null;
        }

        CategoryCode category = place.getCategory().getCode();
        GetPlaceDetailResponseDto cached = findCachedDetail(place.getId(), category);
        if (cached != null) {
            return cached;
        }

        // 먼저 등록한 요청이 직접 조회하고, 나머지는 그 결과를 기다린다
        CompletableFuture<GetPlaceDetailResponseDto> mine = new CompletableFuture<>();
        CompletableFuture<GetPlaceDetailResponseDto> running = inFlightDetails.putIfAbsent(place.getId(), mine);
        if (running != null) {
            return awaitRunning(running);
        }

        try {
            // 등록하는 사이에 앞선 조회가 끝나 캐시에 넣었을 수 있어 한 번 더 확인한다
            GetPlaceDetailResponseDto detail = findCachedDetail(place.getId(), category);
            if (detail == null) {
                detail = loadPlaceDetail(place, category);
            }
            mine.complete(detail);
            return detail;
        } catch (RuntimeException e) {
            // 기다리는 요청도 같은 실패를 받지 않고 기본 정보만 내려가도록 null로 끝낸다
            mine.complete(null);
            throw e;
        } finally {
            // 성공이든 실패든 끝나면 지워서 실패한 future가 남지 않게 한다
            inFlightDetails.remove(place.getId(), mine);
        }
    }

    /**
     * 캐시된 상세 정보. 만료됐거나, 담을 때와 카테고리가 달라졌으면(수집 변환이 재분류한 경우) 없는 것으로 본다.
     * 카테고리마다 상세 매핑이 달라 이전 분류의 정보가 새 분류의 기본 정보와 섞이면 안 된다
     */
    private GetPlaceDetailResponseDto findCachedDetail(Long placeId, CategoryCode category) {
        CachedDetail cached = detailCache.get(placeId);
        if (cached == null || cached.category() != category || !cached.expiresAt().isAfter(Instant.now())) {
            return null;
        }
        return cached.detail();
    }

    /**
     * TourAPI에서 실제로 불러와 캐시에 넣는다
     */
    private GetPlaceDetailResponseDto loadPlaceDetail(Place place, CategoryCode category) {
        String contentId = place.getSourceId();
        String contentTypeId = toContentTypeId(category);

        // 소개글과 소개 정보는 서로 상관없으니 동시에 부른다. 하나가 실패해도 다른 하나는 살린다
        CompletableFuture<Fetched<String>> overviewFuture = fetchAsync(place,
            () -> tourDetailClient.fetchOverview(contentId));
        CompletableFuture<Fetched<Map<String, String>>> introFuture = fetchAsync(place,
            () -> tourDetailClient.fetchIntro(contentId, contentTypeId));
        Fetched<String> overview = overviewFuture.join();
        Fetched<Map<String, String>> intro = introFuture.join();

        // 둘 다 못 받았으면 내려줄 것이 없다. 캐시하지 않고 다음 요청에서 다시 시도한다
        if (!overview.succeeded() && !intro.succeeded()) {
            return null;
        }

        GetPlaceDetailResponseDto detail = GetPlaceDetailResponseDto.of(category, overview.value(), intro.value());

        // 한쪽만 받은 부분 결과는 캐시하지 않는다. 캐시하면 빠진 정보가 하루 동안 계속 빠져 있고,
        // 동시 조회에서 완전한 캐시 항목을 덮어쓸 수도 있다. (빈 응답은 '받았지만 없음'이라 완전한 결과다)
        if (overview.succeeded() && intro.succeeded()) {
            if (detailCache.size() >= DETAIL_CACHE_MAX_SIZE) {
                detailCache.clear();
            }
            detailCache.put(place.getId(), new CachedDetail(category, detail, Instant.now().plus(DETAIL_CACHE_TTL)));
        }
        return detail;
    }

    /**
     * 전용 풀에서 TourAPI를 부른다. 실패하거나 제한 시간 안에 못 받으면 실패 결과(Fetched.failed)이다
     */
    private <T> CompletableFuture<Fetched<T>> fetchAsync(Place place, Supplier<T> call) {
        try {
            return CompletableFuture.supplyAsync(() -> new Fetched<>(call.get(), true), detailExecutor)
                .completeOnTimeout(Fetched.failed(), DETAIL_WAIT_SECONDS, TimeUnit.SECONDS)
                .exceptionally(e -> logFailure(place, e, Fetched.failed()));
        } catch (RuntimeException e) {
            // 대기열이 가득 차 거절된 경우
            return CompletableFuture.completedFuture(logFailure(place, e, Fetched.failed()));
        }
    }

    /**
     * 같은 장소를 조회 중인 요청의 결과를 제한 시간 동안만 기다린다. 넘으면 null (기본 정보만 내려간다)
     */
    private GetPlaceDetailResponseDto awaitRunning(CompletableFuture<GetPlaceDetailResponseDto> running) {
        try {
            return running.get(DETAIL_WAIT_SECONDS + 1, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private static ExecutorService newDetailExecutor() {
        AtomicInteger threadNumber = new AtomicInteger();
        return new ThreadPoolExecutor(DETAIL_THREAD_COUNT, DETAIL_THREAD_COUNT, 0L, TimeUnit.MILLISECONDS,
            new LinkedBlockingQueue<>(DETAIL_QUEUE_SIZE), runnable -> {
                Thread thread = new Thread(runnable, "place-detail-" + threadNumber.incrementAndGet());
                thread.setDaemon(true);
                return thread;
            });
    }

    @PreDestroy
    void shutdownDetailExecutor() {
        detailExecutor.shutdownNow();
    }

    private <T> T logFailure(Place place, Throwable error, T fallback) {
        log.warn("TourAPI 상세 조회 실패: placeId={}, {}", place.getId(), error.getMessage());
        return fallback;
    }

    /**
     * 우리 카테고리를 TourAPI contentTypeId로 바꾼다. 카페는 TourAPI에서 음식점이다
     */
    private String toContentTypeId(CategoryCode category) {
        return switch (category) {
            case TOUR -> "12";
            case FESTIVAL -> "15";
            case LEISURE -> "28";
            case LODGING -> "32";
            case SHOP -> "38";
            case FOOD, CAFE -> "39";
        };
    }

    /**
     * TourAPI 호출 결과. succeeded 가 false 면 호출이 실패하거나 시간이 초과된 것이고,
     * true 인데 value 가 null 이면 호출은 됐지만 TourAPI에 항목이 없는 것이다
     */
    private record Fetched<T>(T value, boolean succeeded) {

        static <T> Fetched<T> failed() {
            return new Fetched<>(null, false);
        }
    }

    private record CachedDetail(CategoryCode category, GetPlaceDetailResponseDto detail, Instant expiresAt) {
    }
}
