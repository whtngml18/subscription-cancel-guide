package com.whtngml.subscription_cancel_guide.mask;

import com.whtngml.subscription_cancel_guide.domain.MaskSource;

import java.util.ArrayList;
import java.util.List;

/**
 * OCR·AI가 찾은 네모를 가리기에 쓸 모양으로 다듬는다.
 * 좌표가 조금 어긋나도 가려지게 넓히고, 그림 밖은 자르고, 많이 겹치는 네모는 하나로 합친다
 * (관리자가 같은 곳의 네모를 두 번 다루지 않게).
 */
public final class MaskBoxes {
    public static final int PAD = 6;
    public static final int MIN_SIZE = 8;
    public static final int MAX_BOXES = 50;

    private MaskBoxes() {
    }

    public static List<MaskBox> combine(List<MaskBox> ocr, List<MaskBox> ai, int width, int height) {
        List<MaskBox> boxes = new ArrayList<>();
        for (MaskBox box : concat(ocr, ai)) {
            MaskBox padded = pad(box, PAD, width, height);
            if (padded.width() >= MIN_SIZE && padded.height() >= MIN_SIZE) boxes.add(padded);
        }
        boolean merged = true;
        while (merged) {
            merged = false;
            outer:
            for (int i = 0; i < boxes.size(); i++) {
                for (int j = i + 1; j < boxes.size(); j++) {
                    MaskBox a = boxes.get(i);
                    MaskBox b = boxes.get(j);
                    long smaller = Math.min(a.area(), b.area());
                    if (a.intersectionArea(b) * 2 >= smaller) {
                        boxes.set(i, mergePair(a, b));
                        boxes.remove(j);
                        merged = true;
                        break outer;
                    }
                }
            }
        }
        return List.copyOf(boxes);
    }

    /** 사방으로 pad만큼 넓히고 그림 안으로 자른다 */
    public static MaskBox pad(MaskBox box, int pad, int width, int height) {
        int left = Math.max(0, box.x() - pad);
        int top = Math.max(0, box.y() - pad);
        int right = Math.min(width, box.right() + pad);
        int bottom = Math.min(height, box.bottom() + pad);
        return new MaskBox(left, top, Math.max(0, right - left), Math.max(0, bottom - top),
                box.kind(), box.source(), box.checked());
    }

    // 종류는 AI 쪽(뜻을 보고 찾았으므로), 출처는 하나라도 AI면 AI
    private static MaskBox mergePair(MaskBox a, MaskBox b) {
        MaskBox kindFrom = a.source() != MaskSource.AI && b.source() == MaskSource.AI ? b : a;
        MaskSource source = a.source() == MaskSource.AI || b.source() == MaskSource.AI ? MaskSource.AI : a.source();
        return a.union(b, kindFrom.kind(), source);
    }

    private static List<MaskBox> concat(List<MaskBox> first, List<MaskBox> second) {
        List<MaskBox> all = new ArrayList<>(first);
        all.addAll(second);
        return all;
    }
}
