package com.traveltogether.place.repository;

import com.traveltogether.place.entity.Bookmark;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookmarkRepository extends JpaRepository<Bookmark, Long> {

    /**
     * 여행이 북마크한 장소 중, 주어진 장소들에 해당하는 장소 id 조회
     */
    @Query("select b.place.id from Bookmark b where b.trip.id = :tripId and b.place.id in :placeIds")
    Set<Long> findBookmarkedPlaceIds(@Param("tripId") Long tripId, @Param("placeIds") List<Long> placeIds);

    /**
     * 장소 북마크 여부 조회
     */
    boolean existsByTripIdAndPlaceId(Long tripId, Long placeId);

    /**
     * 여행의 북마크 조회
     */
    @EntityGraph(attributePaths = {"place", "place.region", "place.category"})
    List<Bookmark> findByTripIdOrderByIdDesc(Long tripId);

    /**
     * 여행의 장소 북마크 조회 (삭제용, 엔티티 필요)
     */
    Optional<Bookmark> findByTripIdAndPlaceId(Long tripId, Long placeId);


    /**
     * 북마크가 없을 때만 추가한다. 이미 있으면 아무것도 하지 않는다(동시 요청에도 에러 없음)
     * @param tripId
     * @param placeId
     */
    @Modifying
    @Query(value = """
        INSERT INTO bookmark (trip_id, place_id)
        VALUES (:tripId, :placeId)
        ON CONFLICT (trip_id, place_id) DO NOTHING
    """, nativeQuery = true)
    int insertIfAbsent(@Param("tripId") Long tripId, @Param("placeId") Long placeId);

}
