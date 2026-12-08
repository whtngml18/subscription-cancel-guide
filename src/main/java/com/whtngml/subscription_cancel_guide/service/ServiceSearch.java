package com.whtngml.subscription_cancel_guide.service;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 서비스 이름·별칭 검색 (설계 docs/superpowers/specs/2026-12-08-search-upgrade-design.md).
 * 단계와 점수: 같음 100 · 앞부분 90 · 포함 80 · 초성 70 · 자판 변환 65 · 오타 60 - 거리×5.
 * 오타로 찾은 결과는 "혹시 ~?" 제안으로 표시하고, 정확히 찾은 결과가 하나도 없을 때만 보여 준다.
 * 점수가 같으면 먼저 넣은 비교 대상이 이유로 쓰인다.
 */
@Component
public class ServiceSearch {

    /** 서비스 하나의 비교 대상. label은 "서비스 이름", "다른 이름", "운영사", "가맹점명" 같은 표시 이름 */
    public record Candidate(Long serviceId, String serviceName, String value, String label) { }

    /** reason은 결과에 보여 줄 일치 이유, suggestion은 오타로 찾은 제안인지 */
    public record Hit(Long serviceId, int score, String reason, boolean suggestion) { }

    private static final Pattern LEGAL_MARKS = Pattern.compile(
            "주식회사|\\(주\\)|\\(유\\)|유한책임회사|유한회사|\\b(inc|corp|corporation|co|ltd|llc|limited|company)\\b\\.?");
    private static final Pattern SPACES_AND_MARKS = Pattern.compile("[\\s\\p{Punct}·‧・‘’“”]+");
    private static final Pattern LATIN = Pattern.compile("[a-z]+");
    private static final String SERVICE_NAME = "서비스 이름";

    public List<Hit> rank(String query, List<Candidate> candidates) {
        String q = normalize(query == null ? "" : query);
        if (q.isEmpty()) return List.of();
        String converted = converted(q);
        String typed = query.strip();

        Map<Long, Hit> best = new LinkedHashMap<>();
        for (Candidate candidate : candidates) {
            Hit hit = match(q, converted, typed, candidate);
            if (hit == null) continue;
            Hit current = best.get(candidate.serviceId());
            if (current == null || hit.score() > current.score()) best.put(candidate.serviceId(), hit);
        }
        // 정확히 찾은 결과가 있으면 그것만, 없을 때만 오타로 찾은 "혹시 ~?" 제안을 보여 준다
        Comparator<Hit> byScore = Comparator.comparingInt(Hit::score).reversed();
        List<Hit> direct = best.values().stream().filter(h -> !h.suggestion()).sorted(byScore).toList();
        if (!direct.isEmpty()) return direct;
        return best.values().stream().sorted(byScore).toList();
    }

    /** 소문자·공백·문장부호와 (주)·주식회사·Inc. 같은 법인 표기를 없앤다. 법인 표기만 남으면 그대로 둔다 */
    static String normalize(String text) {
        String lower = nfkcKeepingJamo(text).toLowerCase(Locale.ROOT);
        String stripped = clean(LEGAL_MARKS.matcher(lower).replaceAll(" "));
        return stripped.isEmpty() ? clean(lower) : stripped;
    }

    private Hit match(String q, String converted, String typed, Candidate candidate) {
        String value = normalize(candidate.value());
        if (value.isEmpty()) return null;

        int direct = directScore(q, value);
        if (direct > 0) return new Hit(candidate.serviceId(), direct, matchedReason(candidate), false);

        if (q.length() >= 2 && HangulText.isAllInitials(q) && HangulText.initials(value).startsWith(q)) {
            return new Hit(candidate.serviceId(), 70, "초성 일치", false);
        }
        if (converted != null && directScore(converted, value) > 0) {
            String reason = "'" + typed + "'" + objectParticle(typed) + " '" + converted + "'" + directionParticle(converted) + " 바꿔 찾았어요";
            return new Hit(candidate.serviceId(), 65, reason, false);
        }

        String qj = HangulText.jamo(q);
        if (qj.length() <= 2) return null;
        String vj = HangulText.jamo(value);
        int distance = HangulText.distance(qj, vj);
        if (vj.length() > qj.length()) distance = Math.min(distance, HangulText.distance(qj, vj.substring(0, qj.length())));
        if (distance > allowedTypos(qj.length())) return null;
        String reason = "혹시 '" + candidate.serviceName() + "'" + objectParticle(candidate.serviceName()) + " 찾으셨나요?";
        return new Hit(candidate.serviceId(), 60 - distance * 5, reason, true);
    }

    private static int directScore(String q, String value) {
        if (value.equals(q)) return 100;
        if (value.startsWith(q)) return 90;
        if (value.contains(q)) return 80;
        return 0;
    }

    private static String matchedReason(Candidate candidate) {
        return SERVICE_NAME.equals(candidate.label()) ? "서비스 이름 일치" : candidate.label() + " 일치 · " + candidate.value();
    }

    /** 한/영 전환을 잊고 친 검색어를 반대 자판으로 바꾼 값. 바꿀 수 없으면 null */
    private static String converted(String q) {
        String result = null;
        if (LATIN.matcher(q).matches()) result = normalize(HangulText.qwertyToHangul(q));
        else if (isHangulOnly(q)) result = normalize(HangulText.hangulToQwerty(q));
        return result == null || result.length() < 2 || result.equals(q) ? null : result;
    }

    private static boolean isHangulOnly(String text) {
        return text.chars().allMatch(c -> (c >= 0xAC00 && c <= 0xD7A3) || (c >= 0x3131 && c <= 0x3163));
    }

    private static int allowedTypos(int jamoLength) {
        if (jamoLength <= 6) return 1;
        if (jamoLength <= 12) return 2;
        return 3;
    }

    /** NFKC는 ㄱ·ㅏ 같은 낱자 자모(호환용)를 조합용 자모로 바꿔 초성·자판 변환을 망가뜨리므로 낱자 자모는 그대로 둔다 */
    private static String nfkcKeepingJamo(String text) {
        StringBuilder out = new StringBuilder();
        StringBuilder chunk = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (c >= 0x3131 && c <= 0x318E) {
                out.append(Normalizer.normalize(chunk, Normalizer.Form.NFKC)).append(c);
                chunk.setLength(0);
            } else {
                chunk.append(c);
            }
        }
        return out.append(Normalizer.normalize(chunk, Normalizer.Form.NFKC)).toString();
    }

    private static String clean(String text) {
        return SPACES_AND_MARKS.matcher(text).replaceAll("");
    }

    /** 목적격 조사: 받침 있으면 을, 없으면 를, 한글이 아니면 을(를) */
    private static String objectParticle(String word) {
        int jong = lastJong(word);
        if (jong < 0) return "을(를)";
        return jong == 0 ? "를" : "을";
    }

    /** 방향 조사: 받침 없거나 ㄹ 받침이면 로, 그 밖의 받침이면 으로, 한글이 아니면 (으)로 */
    private static String directionParticle(String word) {
        int jong = lastJong(word);
        if (jong < 0) return "(으)로";
        return jong == 0 || jong == 8 ? "로" : "으로";
    }

    private static int lastJong(String word) {
        if (word.isEmpty()) return -1;
        char last = word.charAt(word.length() - 1);
        if (last < 0xAC00 || last > 0xD7A3) return -1;
        return (last - 0xAC00) % 28;
    }
}
