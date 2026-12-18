package com.traveltogether.place.entity;

import com.traveltogether.global.entity.BaseEntity;
import com.traveltogether.member.entity.Member;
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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Review extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "review_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "place_id", nullable = false)
    private Place place;

    @Column(nullable = false)
    private String content;

    @OneToMany(mappedBy ="review", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ReviewChipSelection> reviewChipSelections = new ArrayList<>();

    // 리뷰 객체 생성
    public static Review create(Member member, Place place, String content){
        Review review = new Review();
        review.member = member;
        review.place = place;
        review.content = content;
        return review;
    }

    // 리뷰에 칩 붙이기
    public void addReviewChip(ReviewChip reviewChip){
        reviewChipSelections.add(ReviewChipSelection.of(this, reviewChip));
    }
}
