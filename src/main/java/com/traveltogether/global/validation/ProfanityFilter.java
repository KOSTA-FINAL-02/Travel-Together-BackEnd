package com.traveltogether.global.validation;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 욕설·음란·혐오 표현 검사.
 * 멀쩡한 글을 막지 않는 것을 먼저 생각해, 뜻이 분명한 말만 넣는다. 빠져나간 글은 신고와 차단으로 처리한다.
 * 말을 더하면 ProfanityFilterTest에 막을 말과 막으면 안 되는 말을 함께 더한다
 */
public final class ProfanityFilter {

	/** 글자 사이에 끼운 기호·숫자·자음 ("시1발", "병.신"). "다시 발표" 같은 말이 걸리지 않게 띄어쓰기는 넣지 않는다 */
	private static final String GAP = "[^가-힣a-z\\s]{0,3}";

	/** 앞에 한글이나 숫자가 붙지 않은 낱말의 시작 ("8시발 열차", "다시빨리"를 거른다) */
	private static final String START = "(?<![가-힣0-9])";

	/** 초성만 쓴 욕은 앞뒤에 다른 초성이 없을 때만 본다 (ㅋㅋ, ㅎㅎ는 붙어도 된다) */
	private static final String JAMO_START = "(?<![ㄱ-ㅎ&&[^ㅋㅎ]])";
	private static final String JAMO_END = "(?![ㄱ-ㅎ&&[^ㅋㅎ]])";

	private static final Pattern PROFANITY = Pattern.compile(Stream.of(
		// 욕설. 시발점·시발역이나 "개시 발표"를 붙여 쓴 말은 뺀다
		"(?:" + START + "|(?<=" + START + "[아와야어에개]))시" + GAP + "발(?![점역지행차주표견권매송신생전리]|택시|자동차)",
		START + "시" + GAP + "[팔빨](?!리)",
		"(?<![날글저맘말솜불마])씨" + GAP + "[발팔빨]",
		"씹" + GAP + "(?:할|새|년|놈)",
		"(?<![발질염성])[병븅]" + GAP + "신(?![고청])",
		"(?<![0-9한두세네몇])개" + GAP + "(?:[새쌔세]" + GAP + "끼|색" + GAP + "[끼기])",
		"[이저그]" + GAP + "새" + GAP + "끼(?!손|발|줄|고양|강아|돼지)",
		"지" + GAP + "랄",
		"[좆좇썅]",
		"쌍" + GAP + "[년놈](?!도)",
		"미친" + GAP + "년",
		"느금마|엠창|니" + GAP + "[애에]미",
		JAMO_START + "(?:[ㅅㅆ]ㅂ(?:ㄴ|ㄹㅁ)?|ㅂㅅ|ㅄ|ㅈㄹ)" + JAMO_END,
		// 음란
		"(?<!에)섹" + GAP + "스|섹파|포르노|조건만남|원조교제",
		START + "(?:야동(?!네)|창녀(?!석)|강간|자위(?![대권적]))",
		// 혐오
		"짱깨|쪽바리|깜둥이|틀딱|한남충|맘충(?![전분])|(?:김치|된장)녀(?!석)",
		// 영어
		"(?<![a-z])(?:mother)?f" + GAP + "u" + GAP + "c" + GAP + "k",
		"(?<![a-z])(?:(?:bull)?shit|bitch(?:es)?|assholes?|cunts?|nigg(?:er|a)s?|porn(?:o|hub)?)(?![a-z])"
	).collect(Collectors.joining("|")));

	private ProfanityFilter() {
	}

	/** 막아야 할 표현이 있으면 true. null이면 false */
	public static boolean contains(String text) {
		if (text == null) {
			return false;
		}
		// 자음과 모음이 나뉘어 온 한글을 합친다
		String normalized = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
		return PROFANITY.matcher(normalized).find();
	}
}
