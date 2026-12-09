package com.whtngml.subscription_cancel_guide.ai;

import com.whtngml.subscription_cancel_guide.domain.MaskKind;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// AI 결과에 개인정보 모양 글자(이메일, 휴대폰 번호, 카드 번호)가 섞였는지 본다.
// "1:1 문의", "고객센터 1588-0000" 같은 메뉴 이름은 걸리지 않게 휴대폰(01x)과 13자리 이상 숫자만 본다.
public final class PersonalInfo {

    private static final List<Rule> RULES = List.of(
            new Rule(Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+"), MaskKind.EMAIL),
            new Rule(Pattern.compile("01[016789][-. ]?\\d{3,4}[-. ]?\\d{4}"), MaskKind.PHONE),
            new Rule(Pattern.compile("\\d(?:[ -]?\\d){12,18}"), MaskKind.CARD)
    );

    private PersonalInfo() {
    }

    public static boolean contains(String text) {
        return text != null && RULES.stream().anyMatch(rule -> rule.pattern().matcher(text).find());
    }

    /** 개인정보 모양 글자가 어디에 있는지(글자 범위)와 종류를 앞에서부터 돌려준다 (캡처 가리기용) */
    public static List<Match> find(String text) {
        if (text == null) return List.of();
        List<Match> matches = new ArrayList<>();
        for (Rule rule : RULES) {
            Matcher matcher = rule.pattern().matcher(text);
            while (matcher.find()) {
                matches.add(new Match(matcher.start(), matcher.end(), rule.kind()));
            }
        }
        matches.sort(Comparator.comparingInt(Match::start));
        return List.copyOf(matches);
    }

    public record Match(int start, int end, MaskKind kind) {
    }

    private record Rule(Pattern pattern, MaskKind kind) {
    }
}
