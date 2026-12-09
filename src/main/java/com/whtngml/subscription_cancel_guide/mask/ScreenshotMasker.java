package com.whtngml.subscription_cancel_guide.mask;

import com.whtngml.subscription_cancel_guide.ai.PrivacyBoxClient;
import com.whtngml.subscription_cancel_guide.ai.PrivacyBoxException;
import com.whtngml.subscription_cancel_guide.domain.MaskKind;
import com.whtngml.subscription_cancel_guide.domain.MaskSource;
import com.whtngml.subscription_cancel_guide.domain.MaskStatus;
import com.whtngml.subscription_cancel_guide.domain.SubmissionScreenshot;
import com.whtngml.subscription_cancel_guide.domain.SubmissionStatus;
import com.whtngml.subscription_cancel_guide.repository.SubmissionScreenshotRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 제보 캡처의 개인정보 자동 가리기와 관리자 고치기.
 * 원본은 DB에만 두고, 화면과 AI에는 회색 네모를 칠한 그림만 내보낸다.
 * 관리자는 네모를 더할 수만 있고, 빼는 것은 OCR과 AI가 둘 다 "개인정보 아님"이라고 할 때만이다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScreenshotMasker {
    static final int MAX_ATTEMPTS = 3;

    private final SubmissionScreenshotRepository screenshots;
    private final OcrReader ocr;
    private final PrivacyBoxClient privacy;
    private final MaskBoxesJson masksJson;
    private final MaskRenderer renderer;

    // ---------- 자동 가리기 (뒤에서 처리) ----------

    @Transactional(readOnly = true)
    public List<Long> pendingIds(int limit) {
        return screenshots.findMaskPendingIds(SubmissionStatus.PENDING, PageRequest.of(0, limit));
    }

    @Transactional
    public void processOne(Long screenshotId) {
        SubmissionScreenshot screenshot = screenshots.findById(screenshotId).orElse(null);
        if (screenshot == null || !screenshot.getSubmission().isPending()
                || screenshot.effectiveMaskStatus() != MaskStatus.PENDING) {
            return;
        }
        byte[] jpeg = screenshot.getData();
        Dimension size = renderer.size(jpeg);
        List<MaskBox> ocrBoxes = ocrBoxes(jpeg);
        List<MaskBox> aiBoxes;
        try {
            aiBoxes = privacy.findBoxes(jpeg, size.width, size.height);
        } catch (PrivacyBoxException e) {
            screenshot.recordMaskFailure(MAX_ATTEMPTS);
            log.warn("캡처 {} 자동 가리기 실패 ({}번째)", screenshotId, screenshot.getMaskAttempts());
            return;
        }
        List<MaskBox> boxes = new ArrayList<>(adminBoxes(screenshot));
        boxes.addAll(MaskBoxes.combine(ocrBoxes, aiBoxes, size.width, size.height));
        screenshot.markMasked(masksJson.write(boxes));
        log.info("캡처 {} 가림 끝 (네모 {}개)", screenshotId, boxes.size());
    }

    private List<MaskBox> ocrBoxes(byte[] jpeg) {
        if (!ocr.isAvailable()) return List.of();
        try {
            return OcrMaskFinder.find(ocr.read(jpeg));
        } catch (OcrException e) {
            log.warn("OCR 실패: {}", e.getMessage());
            return List.of();
        }
    }

    // 깨진 목록이면 관리자 네모도 알 수 없으므로 빈 목록 (처리 결과로 새로 채운다)
    private List<MaskBox> adminBoxes(SubmissionScreenshot screenshot) {
        try {
            return masksJson.read(screenshot.getMasksJson()).stream()
                    .filter(box -> box.source() == MaskSource.ADMIN).toList();
        } catch (IllegalStateException e) {
            return List.of();
        }
    }

    // ---------- 보여 주기 ----------

    /** 가린 그림. 아직 가리기 전이면 404, 실패했거나 네모 목록이 깨졌으면 전체 회색 */
    @Transactional(readOnly = true)
    public byte[] maskedImage(Long submissionId, int order) {
        SubmissionScreenshot screenshot = find(submissionId, order);
        return switch (screenshot.effectiveMaskStatus()) {
            case PENDING -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            case FAILED -> renderer.fullGray(screenshot.getData());
            case DONE -> {
                try {
                    yield renderer.render(screenshot.getData(), masksJson.read(screenshot.getMasksJson()));
                } catch (IllegalStateException e) {
                    yield renderer.fullGray(screenshot.getData());
                }
            }
        };
    }

    @Transactional(readOnly = true)
    public List<ScreenshotMaskView> views(Long submissionId) {
        return screenshots.findForSubmission(submissionId).stream().map(this::toView).toList();
    }

    @Transactional(readOnly = true)
    public ScreenshotMaskView view(Long submissionId, int order) {
        return toView(find(submissionId, order));
    }

    /** [그림 만들기]에 보낼 가린 그림. 가림이 끝난 캡처만, 순서 번호 → 그림 */
    @Transactional(readOnly = true)
    public Map<Integer, byte[]> maskedForAi(Long submissionId) {
        Map<Integer, byte[]> images = new LinkedHashMap<>();
        for (SubmissionScreenshot screenshot : screenshots.findForSubmission(submissionId)) {
            if (screenshot.effectiveMaskStatus() != MaskStatus.DONE) continue;
            try {
                images.put(screenshot.getImageOrder(),
                        renderer.render(screenshot.getData(), masksJson.read(screenshot.getMasksJson())));
            } catch (IllegalStateException e) {
                // 네모 목록이 깨진 캡처는 보내지 않는다
            }
        }
        return images;
    }

    private ScreenshotMaskView toView(SubmissionScreenshot screenshot) {
        Dimension size = renderer.size(screenshot.getData());
        List<MaskBox> boxes;
        boolean broken = false;
        try {
            boxes = masksJson.read(screenshot.getMasksJson());
        } catch (IllegalStateException e) {
            boxes = List.of();
            broken = true;
        }
        return new ScreenshotMaskView(screenshot.getImageOrder(), screenshot.effectiveMaskStatus(),
                size.width, size.height, boxes, broken);
    }

    // ---------- 관리자 고치기 ----------

    @Transactional
    public void addManual(Long submissionId, int order, int x, int y, int width, int height) {
        SubmissionScreenshot screenshot = editable(submissionId, order);
        if (screenshot.effectiveMaskStatus() != MaskStatus.DONE) throw conflict();
        List<MaskBox> boxes = readOrConflict(screenshot);
        Dimension size = renderer.size(screenshot.getData());
        if (x < 0 || y < 0 || x + width > size.width || y + height > size.height) {
            throw new MaskEditException("네모가 그림 밖으로 나갔어요.");
        }
        if (width < MaskBoxes.MIN_SIZE || height < MaskBoxes.MIN_SIZE) {
            throw new MaskEditException("네모가 너무 작아요. 8px 이상으로 그려 주세요.");
        }
        if (boxes.size() >= MaskBoxes.MAX_BOXES) {
            throw new MaskEditException("네모는 한 장에 50개까지 그릴 수 있어요.");
        }
        List<MaskBox> updated = new ArrayList<>(boxes);
        updated.add(new MaskBox(x, y, width, height, MaskKind.MANUAL, MaskSource.ADMIN, false));
        screenshot.updateMasks(masksJson.write(updated));
    }

    @Transactional
    public VerifyResult verify(Long submissionId, int order, int index) {
        SubmissionScreenshot screenshot = editable(submissionId, order);
        if (screenshot.effectiveMaskStatus() != MaskStatus.DONE) throw conflict();
        List<MaskBox> boxes = readOrConflict(screenshot);
        if (index < 0 || index >= boxes.size()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        MaskBox box = boxes.get(index);
        if (box.source() == MaskSource.ADMIN || box.checked()) throw conflict();
        if (!ocr.isAvailable()) return VerifyResult.OCR_UNAVAILABLE;

        byte[] crop = renderer.crop(screenshot.getData(), box);
        boolean personal;
        try {
            personal = OcrMaskFinder.hasPersonalInfo(ocr.read(crop)) || privacy.isPersonal(crop);
        } catch (OcrException e) {
            personal = true;
        }
        List<MaskBox> updated = new ArrayList<>(boxes);
        if (personal) {
            updated.set(index, box.withChecked());
            screenshot.updateMasks(masksJson.write(updated));
            return VerifyResult.KEPT;
        }
        updated.remove(index);
        screenshot.updateMasks(masksJson.write(updated));
        return VerifyResult.REMOVED;
    }

    /** OCR·AI 네모를 지우고 처음부터 다시 찾는다. 관리자 네모는 남긴다 (지우면 그 자리가 보이게 된다) */
    @Transactional
    public void redetect(Long submissionId, int order) {
        SubmissionScreenshot screenshot = editable(submissionId, order);
        screenshot.resetMask(masksJson.write(adminBoxes(screenshot)));
    }

    @Transactional
    public void retry(Long submissionId, int order) {
        SubmissionScreenshot screenshot = editable(submissionId, order);
        if (screenshot.effectiveMaskStatus() != MaskStatus.FAILED) throw conflict();
        screenshot.resetMask(masksJson.write(adminBoxes(screenshot)));
    }

    private SubmissionScreenshot find(Long submissionId, int order) {
        return screenshots.findBySubmissionIdAndImageOrder(submissionId, order)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private SubmissionScreenshot editable(Long submissionId, int order) {
        SubmissionScreenshot screenshot = find(submissionId, order);
        if (!screenshot.getSubmission().isPending()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "검토가 끝난 제보예요.");
        }
        return screenshot;
    }

    private List<MaskBox> readOrConflict(SubmissionScreenshot screenshot) {
        try {
            return masksJson.read(screenshot.getMasksJson());
        } catch (IllegalStateException e) {
            throw conflict();
        }
    }

    private static ResponseStatusException conflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT);
    }
}
