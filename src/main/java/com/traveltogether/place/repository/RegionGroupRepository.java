package com.traveltogether.place.repository;

import com.traveltogether.place.entity.RegionGroup;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegionGroupRepository extends JpaRepository<RegionGroup, Long> {

    /**
     * 도 - 지역 오름차순 조회
     */
    @EntityGraph(attributePaths = "regions")
    List<RegionGroup> findAllByOrderByIdAsc();
}
