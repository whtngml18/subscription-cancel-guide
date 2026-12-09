package com.whtngml.subscription_cancel_guide.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ValueDeserializer;

/**
 * 단계를 실제 캡처로 보여 줄 때의 정보 (AI 단계 JSON의 capture 칸). 둘 중 하나만 있다.
 * - plan: 검토 중 관리자가 정한 계획(캡처 순서 번호, 누를 곳, 확인한 때의 캡처 판 번호)
 * - id: 승인 때 만든 안내용 이미지(guide_capture) 번호 — 공개 결제처 안내에 남는다
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record StepCapture(Plan plan, Long id) {

    public record Plan(int order, int x, int y, int width, int height, long version) {
    }

    public static StepCapture ofPlan(Plan plan) {
        return new StepCapture(plan, null);
    }

    public static StepCapture ofId(long id) {
        return new StepCapture(null, id);
    }

    /** AI 단계 JSON 안에서 읽을 때: 틀린 값은 오류 대신 null (그 단계만 캡처 없이) */
    public static class Lenient extends ValueDeserializer<StepCapture> {
        @Override
        public StepCapture deserialize(JsonParser parser, DeserializationContext context) {
            JsonNode node = context.readTree(parser);
            try {
                return parse(node);
            } catch (RuntimeException e) {
                return null;
            }
        }

        private static StepCapture parse(JsonNode node) {
            if (node == null || !node.isObject()) return null;
            JsonNode plan = node.get("plan");
            JsonNode id = node.get("id");
            boolean hasPlan = plan != null && !plan.isNull();
            boolean hasId = id != null && !id.isNull();
            if (hasPlan == hasId) return null;
            if (hasId) {
                if (!id.isIntegralNumber() || id.longValue() < 1) return null;
                return ofId(id.longValue());
            }
            int order = intField(plan, "order");
            int x = intField(plan, "x");
            int y = intField(plan, "y");
            int width = intField(plan, "width");
            int height = intField(plan, "height");
            JsonNode version = plan.get("version");
            if (version == null || !version.isIntegralNumber()) return null;
            if (order < 1 || x < 0 || y < 0 || width < 1 || height < 1 || version.longValue() < 0) return null;
            return ofPlan(new Plan(order, x, y, width, height, version.longValue()));
        }

        private static int intField(JsonNode node, String name) {
            JsonNode value = node.get(name);
            if (value == null || !value.isIntegralNumber()) throw new IllegalArgumentException(name);
            return value.intValue();
        }
    }
}
