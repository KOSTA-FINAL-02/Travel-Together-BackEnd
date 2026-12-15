package com.traveltogether.place.entity;

import com.traveltogether.trip.entity.Trip;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Region {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "region_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "region_group_id", nullable = false)
    private RegionGroup regionGroup;

    @Column(length = 50, nullable = false)
    private String regionName;

    @OneToMany(mappedBy = "region")
    private List<RegionLegalDong> regionLegalDongs = new ArrayList<>();

    @OneToMany(mappedBy = "region")
    private List<Place> places = new ArrayList<>();

}
