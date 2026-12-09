package com.whtngml.subscription_cancel_guide.mask;

import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

// 캡처의 가릴 네모 목록을 DB 칸(masks_json)에 JSON으로 저장하고 읽는다
@Component
public class MaskBoxesJson {
    private static final TypeReference<List<MaskBox>> LIST = new TypeReference<>() {
    };

    private final JsonMapper jsonMapper;

    public MaskBoxesJson(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public String write(List<MaskBox> boxes) {
        return jsonMapper.writeValueAsString(boxes);
    }

    /** 비어 있으면 빈 목록. 형식이 틀리면 IllegalStateException (부르는 쪽은 원본이 보이지 않게 전체를 가린다) */
    public List<MaskBox> read(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<MaskBox> boxes = jsonMapper.readValue(json, LIST);
            if (boxes == null || boxes.stream().anyMatch(box -> box == null || box.kind() == null || box.source() == null)) {
                throw new IllegalStateException("가릴 네모 목록을 읽을 수 없어요.");
            }
            return List.copyOf(boxes);
        } catch (JacksonException e) {
            throw new IllegalStateException("가릴 네모 목록을 읽을 수 없어요.", e);
        }
    }
}
