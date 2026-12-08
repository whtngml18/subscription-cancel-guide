package com.whtngml.subscription_cancel_guide.dto;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 안내 그림 화면 명세 (설계 2026-12-08-guide-picture-design.md 4장)
class ScreenSpecTest {

    private static final String PLAY_PROFILE = """
            {"frame":"PHONE_ANDROID","screenType":"LIST",
             "header":{"title":"Play 스토어","back":false,"actions":[{"label":"프로필 아이콘","target":true}]},
             "parts":[{"kind":"ROW","label":"추천","cell":"r1c1"},{"kind":"ROW","label":"인기 차트","cell":"r2c1"}],
             "tabBar":{"items":["게임","앱","검색"],"active":"앱"}}
            """;

    @Test
    void readsAndPlacesPartsIn3x3Grid() {
        ScreenSpec spec = ScreenSpec.read(PLAY_PROFILE);
        assertEquals(ScreenSpec.Frame.PHONE_ANDROID, spec.frame());
        assertEquals("Play 스토어", spec.header().title());
        List<List<List<ScreenSpec.Part>>> grid = spec.grid();
        assertEquals(3, grid.size());
        assertEquals("추천", grid.get(0).get(0).get(0).label());
        assertEquals("인기 차트", grid.get(1).get(0).get(0).label());
        assertTrue(grid.get(2).get(2).isEmpty());
        assertEquals("프로필 아이콘", spec.targetLabel());
        assertEquals("안내용 예시 화면. Play 스토어 화면에서 프로필 아이콘을(를) 누르세요", spec.ariaLabel());
    }

    @Test
    void dialogButtonCanBeTheTarget() {
        ScreenSpec spec = ScreenSpec.read("""
                {"frame":"PHONE_IOS","screenType":"DIALOG","header":{"title":"구독"},
                 "dialog":{"title":"구독을 취소할까요?","buttons":["취소","확인"],"target":"확인"}}
                """);
        assertEquals("확인", spec.targetLabel());
    }

    @Test
    void exactlyOneTarget() {
        assertThrows(IllegalArgumentException.class, () -> ScreenSpec.read("""
                {"frame":"PHONE_ANDROID","header":{"title":"홈"},"parts":[{"kind":"ROW","label":"설정","cell":"r1c1"}]}
                """));
        assertThrows(IllegalArgumentException.class, () -> ScreenSpec.read("""
                {"frame":"PHONE_ANDROID","header":{"title":"홈","actions":[{"label":"프로필","target":true}]},
                 "parts":[{"kind":"ROW","label":"설정","cell":"r1c1","target":true}]}
                """));
    }

    @Test
    void rejectsBadCellsLongLabelsAndPersonalInfo() {
        assertThrows(IllegalArgumentException.class, () -> ScreenSpec.read("""
                {"frame":"PHONE_ANDROID","header":{"title":"홈"},"parts":[{"kind":"ROW","label":"설정","cell":"r4c1","target":true}]}
                """));
        assertThrows(IllegalArgumentException.class, () -> ScreenSpec.read("""
                {"frame":"PHONE_ANDROID","header":{"title":"홈"},"parts":[{"kind":"ROW","label":"%s","cell":"r1c1","target":true}]}
                """.formatted("가".repeat(51))));
        assertThrows(IllegalArgumentException.class, () -> ScreenSpec.read("""
                {"frame":"PHONE_ANDROID","header":{"title":"user@example.com"},"parts":[{"kind":"ROW","label":"설정","cell":"r1c1","target":true}]}
                """));
        assertThrows(IllegalArgumentException.class, () -> ScreenSpec.read("{not json"));
    }

    @Test
    void readOrNullForStoredValues() {
        assertNull(ScreenSpec.readOrNull(null));
        assertNull(ScreenSpec.readOrNull("{broken"));
        assertEquals("Play 스토어", ScreenSpec.readOrNull(PLAY_PROFILE).header().title());
    }
}
