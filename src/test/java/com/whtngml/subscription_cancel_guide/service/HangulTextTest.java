package com.whtngml.subscription_cancel_guide.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 검색에 쓰는 한글 도구: 자모 분해, 초성, 한/영 자판 변환, 오타 거리
class HangulTextTest {

    @Test
    void jamoSplitsSyllablesAndCompoundLetters() {
        assertEquals("ㄴㅔㅅㅍㅡㄹㄹㅣㄱㅅㅡ", HangulText.jamo("넷플릭스"));
        // 겹모음(ㅘ)과 겹받침(ㄺ)은 낱자로 나눈다
        assertEquals("ㄱㅗㅏㄷㅏㄹㄱ", HangulText.jamo("과닭"));
        assertEquals("netflix", HangulText.jamo("netflix"));
    }

    @Test
    void initialsOfSyllables() {
        assertEquals("ㄴㅍㄹㅅ", HangulText.initials("넷플릭스"));
        assertTrue(HangulText.isAllInitials("ㄴㅍㄹㅅ"));
        assertFalse(HangulText.isAllInitials("넷플"));
        assertFalse(HangulText.isAllInitials("ㅏ"));
    }

    @Test
    void englishKeysTypedInsteadOfHangul() {
        // 한/영 전환을 잊고 "넷플릭스"를 친 경우
        assertEquals("넷플릭스", HangulText.qwertyToHangul("sptvmfflrtm"));
        assertEquals("멜론", HangulText.qwertyToHangul("apffhs"));
        assertEquals("티빙", HangulText.qwertyToHangul("xlqld"));
    }

    @Test
    void hangulKeysTypedInsteadOfEnglish() {
        // 영어를 한글 상태로 친 경우 (입력기가 일부를 음절로 묶어도 된다)
        assertEquals("netflix", HangulText.hangulToQwerty("ㅜㄷㅅ리ㅑㅌ"));
        assertEquals("spotify", HangulText.hangulToQwerty("네ㅐ샤료"));
    }

    @Test
    void editDistanceCountsAdjacentSwapAsOne() {
        assertEquals(0, HangulText.distance("abc", "abc"));
        assertEquals(1, HangulText.distance("abc", "abd"));
        assertEquals(1, HangulText.distance("abcd", "abdc"));
        assertEquals(1, HangulText.distance(HangulText.jamo("넷플릭쓰"), HangulText.jamo("넷플릭스")));
    }
}
