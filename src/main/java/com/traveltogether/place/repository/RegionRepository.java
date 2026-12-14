package com.traveltogether.place.repository;

import com.traveltogether.place.entity.Region;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface RegionRepository extends JpaRepository<Region, Long> {
    @Query("select r from Region r join fetch r.regionGroup g order by g.id, r.id")
    List<Region> findAllWithGroup();
}
