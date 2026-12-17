package com.traveltogether.trip.entity;

import com.traveltogether.global.entity.BaseEntity;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.place.entity.Bookmark;
import com.traveltogether.place.entity.Region;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import tools.jackson.core.ObjectReadContext.Base;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Trip extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "trip_id")
    private Long id;

    @Column(length = 20, nullable = false)
    private String tripName;

    @Column(nullable = false)
    private int duration;

    private LocalDate startDate;
    private LocalDate endDate;

    @Column(nullable = false, unique = true)
    private String invitationCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "region_id", nullable = false)
    private Region region;

    @OneToMany(mappedBy = "trip", cascade = CascadeType.REMOVE)
    private List<Bookmark> bookmarks = new ArrayList<>();

    @OneToMany(mappedBy = "trip", cascade = CascadeType.REMOVE)
    private List<TripMember> tripMembers = new ArrayList<>();

    /**
     * 수정 입력값 검증
     */
    public void update(String tripName, LocalDate startDate, LocalDate endDate) {
        LocalDate newStartDate = startDate != null ? startDate : this.startDate;
        LocalDate newEndDate = endDate != null ? endDate : this.endDate;

        if (newStartDate != null && newEndDate != null) {
            if (newEndDate.isBefore(newStartDate)) {
                throw new CustomException(ErrorCode.INVALID_INPUT);
            }
            this.duration = (int) ChronoUnit.DAYS.between(newStartDate, newEndDate) + 1;
        }

        if (tripName != null) {
            this.tripName = tripName;
        }
        this.startDate = newStartDate;
        this.endDate = newEndDate;
    }

    @Builder
    private Trip(String tripName, int duration, Region region, String invitationCode) {
        this.tripName = tripName;
        this.duration = duration;
        this.region = region;
        this.invitationCode = invitationCode;
    }
}
