package com.traveltogether.member.entity;

import com.traveltogether.global.entity.BaseEntity;
import com.traveltogether.place.entity.Review;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/** 회원. 앱 가입 정보와 정산에 쓰는 이름·계좌번호 */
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

	/** 정산에 쓰는 계좌번호 */
	@Column(name = "account_num", length = 30)
	private String accountNum;

	/** 카카오 회원번호. 이메일로 가입한 회원은 비어 있다 */
	@Column(name = "kakao_id", nullable = true, unique = true)
	private Long kakaoId;

	/** 가입할 때 필요한 값만 받는 생성자 */
	@Builder
	private Member(String email, String password, String nickname, Long kakaoId) {
		this.email = email;
		this.password = password;
		this.nickname = nickname;
		this.kakaoId = kakaoId;
	}

	@OneToMany(mappedBy = "member", cascade = CascadeType.REMOVE, orphanRemoval = true)
	private List<Review> reviews = new ArrayList<>();
}
