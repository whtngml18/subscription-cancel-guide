package com.whtngml.subscription_cancel_guide.service;

import java.util.HashMap;
import java.util.Map;

/**
 * 검색용 한글 도구.
 * - jamo: 음절을 자모로 풀기 (겹모음·겹받침도 낱자로). 오타 거리 계산에 쓴다
 * - initials: 초성만 뽑기 ("넷플릭스" → "ㄴㅍㄹㅅ")
 * - qwertyToHangul / hangulToQwerty: 한/영 전환을 잊고 친 글자를 두벌식 자판 기준으로 바꾸기
 * - distance: 인접한 두 글자 바꿔치기를 1로 세는 편집 거리
 */
final class HangulText {

    private static final String CHO = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ";
    private static final String JUNG = "ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ";
    private static final String JONG = "\0ㄱㄲㄳㄴㄵㄶㄷㄹㄺㄻㄼㄽㄾㄿㅀㅁㅂㅄㅅㅆㅇㅈㅊㅋㅌㅍㅎ";
    private static final int BASE = 0xAC00;
    private static final int LAST = 0xD7A3;

    /** 겹모음·겹받침 → 낱자 두 개 */
    private static final Map<Character, String> SPLIT = new HashMap<>();
    /** 낱자 두 개 → 겹모음·겹받침 (조합할 때) */
    private static final Map<String, Character> VOWEL_PAIR = new HashMap<>();
    private static final Map<String, Character> FINAL_PAIR = new HashMap<>();
    /** 두벌식 자판: 영문 키 → 자모, 자모 → 영문 키 */
    private static final Map<Character, Character> KEY_TO_JAMO = new HashMap<>();
    private static final Map<Character, Character> JAMO_TO_KEY = new HashMap<>();

    static {
        String[][] vowels = {{"ㅘ", "ㅗㅏ"}, {"ㅙ", "ㅗㅐ"}, {"ㅚ", "ㅗㅣ"}, {"ㅝ", "ㅜㅓ"}, {"ㅞ", "ㅜㅔ"}, {"ㅟ", "ㅜㅣ"}, {"ㅢ", "ㅡㅣ"}};
        String[][] finals = {{"ㄳ", "ㄱㅅ"}, {"ㄵ", "ㄴㅈ"}, {"ㄶ", "ㄴㅎ"}, {"ㄺ", "ㄹㄱ"}, {"ㄻ", "ㄹㅁ"}, {"ㄼ", "ㄹㅂ"},
                {"ㄽ", "ㄹㅅ"}, {"ㄾ", "ㄹㅌ"}, {"ㄿ", "ㄹㅍ"}, {"ㅀ", "ㄹㅎ"}, {"ㅄ", "ㅂㅅ"}};
        for (String[] v : vowels) { SPLIT.put(v[0].charAt(0), v[1]); VOWEL_PAIR.put(v[1], v[0].charAt(0)); }
        for (String[] f : finals) { SPLIT.put(f[0].charAt(0), f[1]); FINAL_PAIR.put(f[1], f[0].charAt(0)); }

        String keys = "rRseEfaqQtTdwWczxvgkoOijpPuhynbml";
        String jamo = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎㅏㅐㅒㅑㅓㅔㅖㅕㅗㅛㅜㅠㅡㅣ";
        for (int i = 0; i < keys.length(); i++) {
            KEY_TO_JAMO.put(keys.charAt(i), jamo.charAt(i));
            JAMO_TO_KEY.put(jamo.charAt(i), keys.charAt(i));
        }
    }

    private HangulText() { }

    static String jamo(String text) {
        StringBuilder out = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (isSyllable(c)) {
                int index = c - BASE;
                out.append(CHO.charAt(index / (21 * 28)));
                appendSplit(out, JUNG.charAt(index / 28 % 21));
                int jong = index % 28;
                if (jong > 0) appendSplit(out, JONG.charAt(jong));
            } else {
                appendSplit(out, c);
            }
        }
        return out.toString();
    }

    static String initials(String text) {
        StringBuilder out = new StringBuilder();
        for (char c : text.toCharArray()) {
            out.append(isSyllable(c) ? CHO.charAt((c - BASE) / (21 * 28)) : c);
        }
        return out.toString();
    }

    static boolean isAllInitials(String text) {
        if (text.isEmpty()) return false;
        for (char c : text.toCharArray()) if (CHO.indexOf(c) < 0) return false;
        return true;
    }

    static String qwertyToHangul(String text) {
        Composer composer = new Composer();
        for (char c : text.toCharArray()) {
            Character jamo = KEY_TO_JAMO.get(c);
            if (jamo == null) jamo = KEY_TO_JAMO.get(Character.toLowerCase(c));
            if (jamo == null) composer.other(c);
            else if (JUNG.indexOf(jamo) >= 0) composer.vowel(jamo);
            else composer.consonant(jamo);
        }
        return composer.finish();
    }

    static String hangulToQwerty(String text) {
        StringBuilder out = new StringBuilder();
        for (char c : jamo(text).toCharArray()) {
            Character key = JAMO_TO_KEY.get(c);
            out.append(key == null ? c : key);
        }
        return out.toString();
    }

    /** 편집 거리. 넣기·빼기·바꾸기와 인접한 두 글자 자리바꿈을 각각 1로 센다 */
    static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length()][b.length()];
    }

    private static boolean isSyllable(char c) {
        return c >= BASE && c <= LAST;
    }

    private static void appendSplit(StringBuilder out, char c) {
        String split = SPLIT.get(c);
        out.append(split == null ? String.valueOf(c) : split);
    }

    /** 두벌식 입력기처럼 자모를 음절로 묶는다 */
    private static final class Composer {
        private final StringBuilder out = new StringBuilder();
        private Character cho;
        private Character jung;
        private Character jong;

        void consonant(char c) {
            if (cho != null && jung != null) {
                if (jong == null && JONG.indexOf(c) > 0) { jong = c; return; }
                if (jong != null) {
                    Character pair = FINAL_PAIR.get("" + jong + c);
                    if (pair != null) { jong = pair; return; }
                }
            }
            flush();
            cho = c;
        }

        void vowel(char v) {
            if (jong != null) {
                // 받침을 다음 음절 첫소리로 옮긴다 (겹받침이면 뒤 글자만)
                String split = SPLIT.get(jong);
                char moved;
                if (split != null) { jong = split.charAt(0); moved = split.charAt(1); }
                else { moved = jong; jong = null; }
                flush();
                cho = moved;
                jung = v;
                return;
            }
            if (jung != null) {
                Character pair = VOWEL_PAIR.get("" + jung + v);
                if (pair != null) { jung = pair; return; }
                flush();
                jung = v;
                return;
            }
            jung = v;
        }

        void other(char c) {
            flush();
            out.append(c);
        }

        String finish() {
            flush();
            return out.toString();
        }

        private void flush() {
            if (cho != null && jung != null) {
                int jongIndex = jong == null ? 0 : JONG.indexOf(jong);
                out.append((char) (BASE + (CHO.indexOf(cho) * 21 + JUNG.indexOf(jung)) * 28 + jongIndex));
            } else {
                if (cho != null) out.append(cho);
                if (jung != null) out.append(jung);
            }
            cho = null;
            jung = null;
            jong = null;
        }
    }
}
