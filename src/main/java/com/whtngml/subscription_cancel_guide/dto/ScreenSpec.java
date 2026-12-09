package com.whtngml.subscription_cancel_guide.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.whtngml.subscription_cancel_guide.ai.PersonalInfo;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 안내 그림 한 장의 화면 명세 (설계 docs/superpowers/specs/2026-12-08-guide-picture-design.md 4장).
 * 위쪽 막대(제목·뒤로가기·오른쪽 버튼), 3x3 칸에 놓인 부품, 아래 탭 막대, 확인 팝업으로 화면을 그린다.
 * 누를 곳은 위쪽 버튼·부품·탭·팝업 버튼 중 정확히 하나다.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ScreenSpec(Frame frame, ScreenType screenType, Header header, List<Part> parts, TabBar tabBar, Dialog dialog) {

    public enum Frame { PHONE_ANDROID, PHONE_IOS, TABLET, PC_WEB }

    public enum ScreenType { LIST, SETTINGS, TABS, DIALOG, SHEET, WEB_PAGE }

    public enum PartKind { ROW, TOGGLE, BUTTON, LINK, TEXT }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Header(String title, boolean back, List<Action> actions) {
        public Header { if (actions == null) actions = List.of(); }
    }

    /** 위쪽 막대 오른쪽 버튼 (예: 프로필 아이콘, 검색) */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Action(String label, boolean target) { }

    /** cell은 r1c1(첫째 줄 왼쪽) ~ r3c3(셋째 줄 오른쪽) */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Part(PartKind kind, String label, String cell, boolean target) {
        public String kindClass() { return kind == null ? "row" : kind.name().toLowerCase(); }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TabBar(List<String> items, String active, String target) {
        public TabBar { if (items == null) items = List.of(); }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Dialog(String title, String message, List<String> buttons, String target) {
        public Dialog { if (buttons == null) buttons = List.of(); }
    }

    // 적지 않은 true/false 칸(back, target)은 false로 본다
    private static final JsonMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES).build();
    private static final Pattern CELL = Pattern.compile("r[1-3]c[1-3]");
    private static final int MAX_LABEL = 50;
    private static final int MAX_PARTS = 12;
    private static final int MAX_ITEMS = 5;

    public ScreenSpec {
        if (frame == null) frame = Frame.PHONE_ANDROID;
        if (screenType == null) screenType = ScreenType.LIST;
        if (parts == null) parts = List.of();
    }

    /** 검사까지 마친 화면 명세. 틀리면 IllegalArgumentException(한국어 이유) */
    public static ScreenSpec read(String json) {
        ScreenSpec spec;
        try {
            spec = JSON.readValue(json, ScreenSpec.class);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("화면 명세 JSON 형식이 맞지 않아요.");
        }
        spec.validate();
        return spec;
    }

    /** 저장된 값을 그릴 때: 없거나 틀리면 null (지금 그림으로 대신 그린다) */
    public static ScreenSpec readOrNull(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return read(json);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * AI 명세가 없을 때 단계 값으로 만드는 기본 그림. 위치는 top-right → 위쪽 오른쪽 버튼, top-left → r1c1,
     * bottom → r3c1, 그 밖 → r2c1. 주변 메뉴는 첫째 열의 빈 칸에 위에서부터 하나씩, 남으면 마지막 빈 칸에 쌓는다.
     */
    public static ScreenSpec fromStep(String screen, String target, String position, List<String> otherMenus, Frame frame) {
        List<Action> actions = new ArrayList<>();
        List<Part> parts = new ArrayList<>();
        List<String> freeCells = new ArrayList<>(List.of("r1c1", "r2c1", "r3c1"));
        if ("top-right".equals(position)) {
            actions.add(new Action(target, true));
        } else {
            String cell = switch (position == null ? "" : position) {
                case "top-left" -> "r1c1";
                case "bottom" -> "r3c1";
                default -> "r2c1";
            };
            freeCells.remove(cell);
            parts.add(new Part(PartKind.ROW, target, cell, true));
        }
        List<String> menus = otherMenus == null ? List.of() : otherMenus.stream().filter(menu -> !menu.equals(target)).toList();
        for (int i = 0; i < menus.size(); i++) {
            parts.add(new Part(PartKind.ROW, menus.get(i), freeCells.get(Math.min(i, freeCells.size() - 1)), false));
        }
        // 부품은 위 칸부터 그리므로 칸 순서로 둔다 (같은 칸 안에서는 메뉴 순서 유지)
        parts.sort(java.util.Comparator.comparing(Part::cell));
        return new ScreenSpec(frame, ScreenType.LIST, new Header(screen, false, actions), parts, null, null);
    }

    /**
     * 누를 곳을 이름이 target과 똑같은(앞뒤 공백 무시) 것으로 옮긴 명세. 찾는 순서는 위쪽 버튼 → 부품 → 탭 → 팝업 버튼.
     * 없으면 빈 값 (비슷한 이름을 맞추거나 메뉴를 새로 만들지 않는다)
     */
    public java.util.Optional<ScreenSpec> retarget(String target) {
        String name = target == null ? "" : target.strip();
        String kind = header.actions().stream().anyMatch(action -> name.equals(action.label())) ? "action"
                : parts.stream().anyMatch(part -> name.equals(part.label())) ? "part"
                : tabBar != null && tabBar.items().contains(name) ? "tab"
                : dialog != null && dialog.buttons().contains(name) ? "dialog" : null;
        if (name.isEmpty() || kind == null) return java.util.Optional.empty();

        boolean[] found = {false};
        List<Action> newActions = header.actions().stream().map(action -> {
            boolean hit = kind.equals("action") && !found[0] && name.equals(action.label());
            if (hit) found[0] = true;
            return new Action(action.label(), hit);
        }).toList();
        List<Part> newParts = parts.stream().map(part -> {
            boolean hit = kind.equals("part") && !found[0] && name.equals(part.label());
            if (hit) found[0] = true;
            return new Part(part.kind(), part.label(), part.cell(), hit);
        }).toList();
        TabBar newTabBar = tabBar == null ? null
                : new TabBar(tabBar.items(), tabBar.active(), kind.equals("tab") ? name : null);
        Dialog newDialog = dialog == null ? null
                : new Dialog(dialog.title(), dialog.message(), dialog.buttons(), kind.equals("dialog") ? name : null);
        return java.util.Optional.of(new ScreenSpec(frame, screenType, new Header(header.title(), header.back(), newActions),
                newParts, newTabBar, newDialog));
    }

    /** 기기 틀만 바꾼 명세 */
    public ScreenSpec withFrame(Frame newFrame) {
        return new ScreenSpec(newFrame, screenType, header, parts, tabBar, dialog);
    }

    /** 다른 JSON(AI 단계) 안에 넣을 때: write()와 같은 모양으로 쓴다 */
    public static class Raw extends ValueSerializer<ScreenSpec> {
        @Override
        public void serialize(ScreenSpec value, JsonGenerator gen, SerializationContext context) {
            gen.writeRawValue(value.write());
        }
    }

    /** 다른 JSON(AI 단계) 안에서 읽을 때: 검사에 걸리면 오류 대신 null (그 단계만 명세 없이) */
    public static class Lenient extends ValueDeserializer<ScreenSpec> {
        @Override
        public ScreenSpec deserialize(JsonParser parser, DeserializationContext context) {
            String json = context.readTree(parser).toString();
            try {
                return read(json);
            } catch (RuntimeException e) {
                return null;
            }
        }
    }

    public String write() {
        try {
            return JSON.writeValueAsString(this);
        } catch (JacksonException e) {
            throw new IllegalStateException(e);
        }
    }

    private void validate() {
        if (header == null || blank(header.title())) throw new IllegalArgumentException("화면 제목을 입력해 주세요.");
        label(header.title());
        if (header.actions().size() > 3) throw new IllegalArgumentException("위쪽 버튼은 3개까지예요.");
        header.actions().forEach(action -> label(action.label()));
        if (parts.size() > MAX_PARTS) throw new IllegalArgumentException("부품은 " + MAX_PARTS + "개까지예요.");
        for (Part part : parts) {
            label(part.label());
            if (part.cell() == null || !CELL.matcher(part.cell()).matches()) {
                throw new IllegalArgumentException("부품 위치는 r1c1~r3c3 중 하나예요.");
            }
        }
        if (tabBar != null) {
            if (tabBar.items().size() > MAX_ITEMS) throw new IllegalArgumentException("탭은 " + MAX_ITEMS + "개까지예요.");
            tabBar.items().forEach(ScreenSpec::label);
            if (tabBar.target() != null && !tabBar.items().contains(tabBar.target())) throw new IllegalArgumentException("누를 탭이 탭 목록에 없어요.");
        }
        if (dialog != null) {
            if (dialog.title() != null) label(dialog.title());
            if (dialog.message() != null && (dialog.message().length() > 200 || PersonalInfo.contains(dialog.message()))) {
                throw new IllegalArgumentException("팝업 설명은 200자까지이고 개인정보를 넣을 수 없어요.");
            }
            if (dialog.buttons().size() > 3) throw new IllegalArgumentException("팝업 버튼은 3개까지예요.");
            dialog.buttons().forEach(ScreenSpec::label);
            if (dialog.target() != null && !dialog.buttons().contains(dialog.target())) throw new IllegalArgumentException("누를 팝업 버튼이 버튼 목록에 없어요.");
        }
        long targets = header.actions().stream().filter(Action::target).count()
                + parts.stream().filter(Part::target).count()
                + (tabBar != null && tabBar.target() != null ? 1 : 0)
                + (dialog != null && dialog.target() != null ? 1 : 0);
        if (targets != 1) throw new IllegalArgumentException("누를 곳은 정확히 하나여야 해요.");
    }

    private static void label(String text) {
        if (blank(text) || text.length() > MAX_LABEL) throw new IllegalArgumentException("이름은 1~" + MAX_LABEL + "자로 써 주세요.");
        if (PersonalInfo.contains(text)) throw new IllegalArgumentException("이름에 개인정보(이메일·전화번호·카드번호)를 넣을 수 없어요.");
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }

    /** 그릴 때 쓰는 3x3 칸: [줄][칸] → 그 칸의 부품들 */
    public List<List<List<Part>>> grid() {
        List<List<List<Part>>> rows = new ArrayList<>();
        for (int r = 1; r <= 3; r++) {
            List<List<Part>> row = new ArrayList<>();
            for (int c = 1; c <= 3; c++) {
                String cell = "r" + r + "c" + c;
                row.add(parts.stream().filter(part -> cell.equals(part.cell())).toList());
            }
            rows.add(row);
        }
        return rows;
    }

    public String targetLabel() {
        for (Action action : header.actions()) if (action.target()) return action.label();
        for (Part part : parts) if (part.target()) return part.label();
        if (tabBar != null && tabBar.target() != null) return tabBar.target();
        if (dialog != null && dialog.target() != null) return dialog.target();
        return "";
    }

    public String ariaLabel() {
        return "안내용 예시 화면. " + header.title() + " 화면에서 " + targetLabel() + "을(를) 누르세요";
    }

    public String frameClass() {
        return frame.name().toLowerCase();
    }

    /** 관리자 화면에 보여 줄 기기 틀 이름 */
    public String frameLabel() {
        return switch (frame) {
            case PHONE_ANDROID -> "안드로이드 폰";
            case PHONE_IOS -> "아이폰";
            case TABLET -> "태블릿";
            case PC_WEB -> "PC 웹";
        };
    }
}
