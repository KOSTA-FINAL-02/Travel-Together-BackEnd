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
import java.util.Set;
import java.util.stream.Collectors;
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

    // 리뷰 객체 수정
    public void update(String content, List<ReviewChip> chips){
        this.content = content;

        // 새 목록에 없는 칩 선택은 삭제 - orphanRemoval
        Set<Long> newChipIds = chips.stream().map(ReviewChip::getId).collect(Collectors.toSet());
        reviewChipSelections.removeIf(selection -> !newChipIds.contains(selection.getReviewChip().getId()));

        // 기존에 없던 칩만 추가
        Set<Long> keptChipIds = reviewChipSelections.stream()
            .map(selection -> selection.getReviewChip().getId())
            .collect(Collectors.toSet());
        chips.stream()
            .filter(chip -> !keptChipIds.contains(chip.getId()))
            .forEach(this::addReviewChip);

    }

    // 리뷰에 칩 붙이기
    public void addReviewChip(ReviewChip reviewChip){
        reviewChipSelections.add(ReviewChipSelection.of(this, reviewChip));
    }
}
