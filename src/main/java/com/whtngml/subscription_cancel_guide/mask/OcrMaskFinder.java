package com.whtngml.subscription_cancel_guide.mask;

import com.whtngml.subscription_cancel_guide.ai.PersonalInfo;
import com.whtngml.subscription_cancel_guide.domain.MaskSource;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OCR 단어를 줄 단위로 이어 붙여 이메일·휴대폰·카드 번호 모양을 찾고,
 * 걸린 글자에 해당하는 단어들의 위치를 합쳐 네모로 만든다("010 1234 5678"처럼 여러 단어에 걸쳐도 하나).
 */
public final class OcrMaskFinder {

    private OcrMaskFinder() {
    }

    public static List<MaskBox> find(List<OcrWord> words) {
        List<MaskBox> boxes = new ArrayList<>();
        for (List<OcrWord> line : lines(words)) {
            StringBuilder text = new StringBuilder();
            List<int[]> ranges = new ArrayList<>();
            for (OcrWord word : line) {
                if (!text.isEmpty()) text.append(' ');
                int start = text.length();
                text.append(word.text());
                ranges.add(new int[]{start, text.length()});
            }
            for (PersonalInfo.Match match : PersonalInfo.find(text.toString())) {
                MaskBox box = null;
                for (int i = 0; i < line.size(); i++) {
                    int[] range = ranges.get(i);
                    if (range[0] < match.end() && range[1] > match.start()) {
                        OcrWord word = line.get(i);
                        MaskBox wordBox = new MaskBox(word.left(), word.top(), word.width(), word.height(),
                                match.kind(), MaskSource.OCR, false);
                        box = box == null ? wordBox : box.union(wordBox, match.kind(), MaskSource.OCR);
                    }
                }
                if (box != null) boxes.add(box);
            }
        }
        return List.copyOf(boxes);
    }

    public static boolean hasPersonalInfo(List<OcrWord> words) {
        return !find(words).isEmpty();
    }

    private static List<List<OcrWord>> lines(List<OcrWord> words) {
        Map<String, List<OcrWord>> lines = new LinkedHashMap<>();
        for (OcrWord word : words) {
            lines.computeIfAbsent(word.block() + "/" + word.paragraph() + "/" + word.line(), key -> new ArrayList<>())
                    .add(word);
        }
        List<List<OcrWord>> result = new ArrayList<>();
        for (List<OcrWord> line : lines.values()) {
            line.sort(Comparator.comparingInt(OcrWord::left));
            result.add(line);
        }
        return result;
    }
}
