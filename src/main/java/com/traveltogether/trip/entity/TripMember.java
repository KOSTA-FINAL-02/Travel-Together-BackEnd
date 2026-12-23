package com.traveltogether.trip.entity;

import com.traveltogether.global.entity.BaseEntity;
import com.traveltogether.member.entity.Member;
import com.traveltogether.trip.enums.TripRole;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;

/** 변경된 컬럼만 UPDATE한다. 예산 저장과 탈퇴·강퇴(leftAt)가 서로의 값을 덮어쓰지 않게 하려는 것이다 */
@Entity
@DynamicUpdate
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "trip_member", uniqueConstraints = @UniqueConstraint(columnNames = {"member_id", "trip_id"}))
public class TripMember extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "trip_member_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private TripRole role;

    private LocalDateTime leftAt;
    private LocalDateTime respondedAt;

    // 멤버 본인의 예산
    @Column(name = "budget", nullable = false)
    private int budget;

    // 이 여행방의 채팅 푸시를 받을지
    @Column(name = "chat_notification_enabled", nullable = false)
    private boolean chatNotificationEnabled = true;

    @OneToMany(mappedBy = "tripMember", cascade = CascadeType.REMOVE)
    private List<AvailableDate> availableDates = new ArrayList<>();

    @Builder
    private TripMember( Trip trip, Member member, TripRole role){
        this.trip = trip;
        this.member = member;
        this.role = role;
    }

    // 방장
    public static TripMember createHost(Trip trip, Member member) {
        return new TripMember(trip, member, TripRole.HOST);
    }

    // 멤버
    public static TripMember createGuest(Trip trip, Member member) {
        return new TripMember(trip, member, TripRole.GUEST);
    }

    // 여행 나가기
    public void leave(){
        this.leftAt = LocalDateTime.now();
    }


    // 방장 넘기기 (기존 방장이 탈퇴할 때)
    public void handOverHost(TripMember newHost) {
        this.role = TripRole.GUEST;
        newHost.role = TripRole.HOST;
    }

    // 예산 수정
    public void updateBudget(int budget) {
        this.budget = budget;
    }

    // 채팅 알림 켜기·끄기
    public void updateChatNotification(boolean enabled) {
        this.chatNotificationEnabled = enabled;
    }

}
