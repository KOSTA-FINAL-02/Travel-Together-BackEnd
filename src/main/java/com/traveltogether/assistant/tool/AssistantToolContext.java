package com.traveltogether.assistant.tool;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.ai.chat.model.ToolContext;

import com.traveltogether.assistant.dto.response.CoursePlanResponseDto;

/**
 * 도구가 쓰는 회원·여행 id의 키. 이 값은 모델이 정하는 도구 인자가 아니라 서버가 넣는다
 * (모델 인자로 받으면 다른 여행의 데이터를 읽게 만들 수 있다)
 */
public final class AssistantToolContext {

	public static final String MEMBER_ID = "member_id";
	public static final String TRIP_ID = "trip_id";
	/** 도구가 제안한 일정을 서비스로 돌려주는 AtomicReference */
	public static final String COURSE_PLAN = "course_plan";
	/** 도구가 추천한 장소를 서비스로 돌려주는 AtomicReference */
	public static final String RECOMMENDATIONS = "recommendations";

	private AssistantToolContext() {
	}

	static Long memberId(ToolContext context) {
		return (Long)context.getContext().get(MEMBER_ID);
	}

	static Long tripId(ToolContext context) {
		return (Long)context.getContext().get(TRIP_ID);
	}

	@SuppressWarnings("unchecked")
	static AtomicReference<CoursePlanResponseDto> coursePlan(ToolContext context) {
		return (AtomicReference<CoursePlanResponseDto>)context.getContext().get(COURSE_PLAN);
	}

	@SuppressWarnings("unchecked")
	static AtomicReference<List<PlaceTools.Recommendation>> recommendations(ToolContext context) {
		return (AtomicReference<List<PlaceTools.Recommendation>>)context.getContext().get(RECOMMENDATIONS);
	}
}
