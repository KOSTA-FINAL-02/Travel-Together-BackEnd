package com.traveltogether.trip.entity;

import com.traveltogether.place.entity.Region;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Trip {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "trip_id")
    private Long id;

    private String tripName;

    private int duration;

    private LocalDate startDate;
    private LocalDate endDate;

    private String invitationCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "region_id", nullable = false)
    private Region region;

    /**
     * 수정
     */
    public void update(String tripName, LocalDate startDate, LocalDate endDate){
        if(tripName != null){
            this.tripName = tripName;
        }

        if(startDate != null){
            this.startDate = startDate;
            this.endDate = endDate;
            // TODO duration과 기간 검증
        }
    }

}
