package com.traveltogether.member.entity;

import com.traveltogether.global.entity.BaseEntity;
import com.traveltogether.place.entity.Review;
import jakarta.persistence.*;
import lombok.AccessLevel;
import org.hibernate.annotations.DynamicUpdate;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/** 회원. 앱 가입 정보와 정산에 쓰는 이름·계좌번호 */
// 바뀐 컬럼만 UPDATE한다. 프로필 수정이 그 사이 바뀐 비밀번호를 옛 값으로 덮지 않게 한다
@DynamicUpdate
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "member")
public class Member extends BaseEntity {

	/** 회원 PK */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "member_id")
	private Long id;

	/** 로그인 이메일. 소문자로 저장하며 중복될 수 없다 */
	@Column(name = "email", length = 254, unique = true)
	private String email;

	/** BCrypt로 암호화한 비밀번호 */
	@Column(name = "password", length = 60)
	private String password;

	/** 서비스에서 보여 주는 이름 */
	@Column(name = "nickname", nullable = false, length = 20)
	private String nickname;

	/** 정산에 쓰는 이름 */
	@Column(name = "member_name", nullable = true, length = 20)
	private String memberName;

	@Column(name = "bank_code", nullable = true, length = 3)
	private String bankCode;

	/** 정산에 쓰는 계좌번호 */
	@Column(name = "account_num", nullable = true, length = 30)
	private String accountNum;

	/** 카카오 회원번호. 이메일로 가입한 회원은 비어 있다 */
	@Column(name = "kakao_id", nullable = true, unique = true)
	private Long kakaoId;

	/** Apple 회원번호. Apple로 가입한 회원만 있다 */
	@Column(name = "apple_id", nullable = true, unique = true)
	private String appleId;

	/** Apple이 준 리프레시 토큰. 탈퇴할 때 Apple 계정과의 연결을 끊는 데만 쓴다 */
	@Column(name = "apple_refresh_token", nullable = true)
	private String appleRefreshToken;

	/** 가입할 때 필요한 값만 받는 생성자 */
	@Builder
	private Member(String email, String password, String nickname, Long kakaoId, String appleId,
		String appleRefreshToken) {
		this.email = email;
		this.password = password;
		this.nickname = nickname;
		this.kakaoId = kakaoId;
		this.appleId = appleId;
		this.appleRefreshToken = appleRefreshToken;
	}

	/** null인 값은 바꾸지 않는다. 계좌 세 값은 DTO에서 함께 오는 것을 확인했다 */
	public void update(String nickname, String memberName, String bankCode, String accountNum) {
		if (nickname != null) {
			this.nickname = nickname;
		}
		if (accountNum != null) {
			this.memberName = memberName;
			this.bankCode = bankCode;
			this.accountNum = accountNum;
		}
	}

	/** 비밀번호 변경. 암호화한 값을 받는다 */
	public void updatePassword(String password) {
		this.password = password;
	}

	/** 탈퇴. 로그인과 개인정보에 쓰는 값을 지운다. 남긴 기록이 참조하므로 행은 지우지 않는다 */
	public void withdraw() {
		this.email = null;
		this.password = null;
		this.kakaoId = null;
		this.appleId = null;
		this.appleRefreshToken = null;
		this.nickname = "탈퇴한 회원";
		deleteAccount();
	}

	/** 정산 계좌 삭제. 이름·은행·계좌번호는 함께 지운다 */
	public void deleteAccount() {
		this.memberName = null;
		this.bankCode = null;
		this.accountNum = null;
	}

	/** 가입한 회원은 이메일, 카카오 회원번호, Apple 회원번호 중 하나가 있다. 모두 없으면 탈퇴한 회원이다 */
	public boolean isWithdrawn() {
		return email == null && kakaoId == null && appleId == null;
	}

	@OneToMany(mappedBy = "member", cascade = CascadeType.REMOVE, orphanRemoval = true)
	private List<Review> reviews = new ArrayList<>();
}
