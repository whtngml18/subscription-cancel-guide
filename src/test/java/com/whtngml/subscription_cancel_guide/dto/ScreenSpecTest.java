package com.whtngml.subscription_cancel_guide.dto;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

    // 그림 3b: AI 화면 명세가 없을 때 서버가 단계 값(화면·버튼·위치·주변 메뉴)으로 만드는 기본 그림
    @Test
    void fromStepPutsTopRightTargetInHeader() {
        ScreenSpec spec = ScreenSpec.fromStep("홈", "프로필", "top-right", List.of("추천", "프로필"), ScreenSpec.Frame.PHONE_IOS);
        assertEquals(ScreenSpec.Frame.PHONE_IOS, spec.frame());
        assertEquals("홈", spec.header().title());
        assertEquals(List.of(new ScreenSpec.Action("프로필", true)), spec.header().actions());
        // 누를 곳과 같은 이름의 메뉴는 빼고, 나머지는 위 칸부터
        assertEquals(List.of(new ScreenSpec.Part(ScreenSpec.PartKind.ROW, "추천", "r1c1", false)), spec.parts());
        assertEquals(spec, ScreenSpec.read(spec.write()));
    }

    @Test
    void fromStepMapsPositionsToFirstColumnCells() {
        assertEquals("r1c1", targetCell(ScreenSpec.fromStep("설정", "해지", "top-left", List.of(), ScreenSpec.Frame.PHONE_ANDROID)));
        assertEquals("r2c1", targetCell(ScreenSpec.fromStep("설정", "해지", "middle", List.of(), ScreenSpec.Frame.PHONE_ANDROID)));
        assertEquals("r3c1", targetCell(ScreenSpec.fromStep("설정", "해지", "bottom", List.of(), ScreenSpec.Frame.PHONE_ANDROID)));
        assertEquals("r2c1", targetCell(ScreenSpec.fromStep("설정", "해지", null, List.of(), ScreenSpec.Frame.PHONE_ANDROID)));
    }

    @Test
    void fromStepFillsEmptyCellsWithOtherMenus() {
        ScreenSpec spec = ScreenSpec.fromStep("계정", "멤버십 해지", "middle", List.of("프로필", "알림", "결제", "도움말"), ScreenSpec.Frame.PC_WEB);
        List<List<List<ScreenSpec.Part>>> grid = spec.grid();
        assertEquals(List.of("프로필"), grid.get(0).get(0).stream().map(ScreenSpec.Part::label).toList());
        assertEquals(List.of("멤버십 해지"), grid.get(1).get(0).stream().map(ScreenSpec.Part::label).toList());
        assertEquals(List.of("알림", "결제", "도움말"), grid.get(2).get(0).stream().map(ScreenSpec.Part::label).toList());
        assertEquals("멤버십 해지", spec.targetLabel());
    }

    private static String targetCell(ScreenSpec spec) {
        return spec.parts().stream().filter(ScreenSpec.Part::target).findFirst().orElseThrow().cell();
    }

    // 그림 4단계: 모음 그림을 다른 단계에 쓸 때 누를 곳을 단계의 버튼으로 옮긴다 (이름이 똑같을 때만)
    private static ScreenSpec.Part row(String label, String cell, boolean target) {
        return new ScreenSpec.Part(ScreenSpec.PartKind.ROW, label, cell, target);
    }

    private static final ScreenSpec ACCOUNT = new ScreenSpec(ScreenSpec.Frame.PHONE_ANDROID, ScreenSpec.ScreenType.SETTINGS,
            new ScreenSpec.Header("계정", true, List.of(new ScreenSpec.Action("검색", true), new ScreenSpec.Action("프로필", false))),
            List.of(row("알림", "r1c1", false), row("멤버십 해지", "r2c1", false)),
            new ScreenSpec.TabBar(List.of("홈", "MY"), "MY", null),
            new ScreenSpec.Dialog("해지할까요?", null, List.of("취소", "해지"), null));

    @Test
    void retargetMovesTargetToPart() {
        ScreenSpec moved = ACCOUNT.retarget(" 멤버십 해지 ").orElseThrow();
        assertEquals("멤버십 해지", moved.targetLabel());
        assertTrue(moved.header().actions().stream().noneMatch(ScreenSpec.Action::target));
        assertEquals(moved, ScreenSpec.read(moved.write()));
        assertEquals(ACCOUNT.header().title(), moved.header().title());
    }

    @Test
    void retargetToActionTabAndDialog() {
        ScreenSpec profile = ACCOUNT.retarget("프로필").orElseThrow();
        assertEquals(List.of(new ScreenSpec.Action("검색", false), new ScreenSpec.Action("프로필", true)), profile.header().actions());

        ScreenSpec tab = ACCOUNT.retarget("MY").orElseThrow();
        assertEquals("MY", tab.tabBar().target());
        assertTrue(tab.header().actions().stream().noneMatch(ScreenSpec.Action::target));

        ScreenSpec dialog = ACCOUNT.retarget("해지").orElseThrow();
        assertEquals("해지", dialog.dialog().target());
        assertNull(dialog.tabBar().target());
        assertEquals("해지", dialog.targetLabel());
    }

    @Test
    void retargetPrefersOrder() {
        ScreenSpec both = new ScreenSpec(ScreenSpec.Frame.PHONE_ANDROID, ScreenSpec.ScreenType.LIST,
                new ScreenSpec.Header("홈", false, List.of()), List.of(row("MY", "r3c1", false), row("설정", "r1c1", true)),
                new ScreenSpec.TabBar(List.of("홈", "MY"), "홈", null), null);
        ScreenSpec moved = both.retarget("MY").orElseThrow();
        assertTrue(moved.parts().get(0).target());
        assertFalse(moved.parts().get(1).target());
        assertNull(moved.tabBar().target());
    }

    @Test
    void retargetMissingNameIsEmpty() {
        assertTrue(ACCOUNT.retarget("구독 취소").isEmpty());
    }

    @Test
    void frameLabelIsKorean() {
        assertEquals("안드로이드 폰", ACCOUNT.frameLabel());
        assertEquals("아이폰", ACCOUNT.withFrame(ScreenSpec.Frame.PHONE_IOS).frameLabel());
        assertEquals("태블릿", ACCOUNT.withFrame(ScreenSpec.Frame.TABLET).frameLabel());
        assertEquals("PC 웹", ACCOUNT.withFrame(ScreenSpec.Frame.PC_WEB).frameLabel());
    }
}
