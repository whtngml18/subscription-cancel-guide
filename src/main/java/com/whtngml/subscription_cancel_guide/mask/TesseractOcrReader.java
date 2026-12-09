package com.whtngml.subscription_cancel_guide.mask;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * 서버에 설치된 tesseract 명령을 실행해 단어와 위치(TSV)를 받는다.
 * 실행 파일이 없으면(이 개발 PC 등) isAvailable()이 false이고, 부르는 쪽은 OCR 없이 진행한다.
 * 읽은 글자에는 개인정보가 있을 수 있어 로그에 남기지 않는다.
 */
@Slf4j
@Component
public class TesseractOcrReader implements OcrReader {
    private static final long TIMEOUT_SECONDS = 20;

    private final String command;
    private volatile Boolean available;

    public TesseractOcrReader(@Value("${app.screenshot-mask.tesseract-command}") String command) {
        this.command = command;
    }

    @Override
    public boolean isAvailable() {
        Boolean known = available;
        if (known == null) {
            known = checkVersion();
            available = known;
            if (!known) log.info("tesseract를 찾지 못해 OCR 없이 캡처를 가려요.");
        }
        return known;
    }

    private boolean checkVersion() {
        try {
            Process process = new ProcessBuilder(command, "--version")
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return false;
            }
            return process.exitValue() == 0;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    @Override
    public List<OcrWord> read(byte[] jpeg) {
        Path file = null;
        try {
            file = Files.createTempFile("mask-ocr-", ".jpg");
            Files.write(file, jpeg);
            Process process = new ProcessBuilder(command, file.toString(), "-", "-l", "kor+eng", "--psm", "11", "tsv")
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            CompletableFuture<String> output = CompletableFuture.supplyAsync(() -> readAll(process.getInputStream()));
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new OcrException("OCR 시간 초과");
            }
            if (process.exitValue() != 0) {
                throw new OcrException("OCR 실패 (종료 코드 " + process.exitValue() + ")");
            }
            return parseTsv(output.get(5, TimeUnit.SECONDS));
        } catch (IOException | ExecutionException | java.util.concurrent.TimeoutException e) {
            throw new OcrException("OCR 실행 실패", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OcrException("OCR 중단", e);
        } finally {
            if (file != null) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException e) {
                    log.warn("OCR 임시 파일 삭제 실패");
                }
            }
        }
    }

    private static String readAll(InputStream input) {
        try (input) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new OcrException("OCR 결과 읽기 실패", e);
        }
    }

    /** tesseract TSV에서 단어 행(level 5, 신뢰도 0 이상, 글자 있음)만 꺼낸다 */
    static List<OcrWord> parseTsv(String tsv) {
        List<OcrWord> words = new ArrayList<>();
        String[] rows = tsv.split("\\R");
        for (int i = 1; i < rows.length; i++) {
            String[] cells = rows[i].split("\t", -1);
            if (cells.length < 12 || !"5".equals(cells[0].strip())) continue;
            try {
                if (Double.parseDouble(cells[10].strip()) < 0) continue;
                String text = cells[11].strip();
                if (text.isEmpty()) continue;
                words.add(new OcrWord(text, Integer.parseInt(cells[2].strip()), Integer.parseInt(cells[3].strip()),
                        Integer.parseInt(cells[4].strip()), Integer.parseInt(cells[6].strip()),
                        Integer.parseInt(cells[7].strip()), Integer.parseInt(cells[8].strip()),
                        Integer.parseInt(cells[9].strip())));
            } catch (NumberFormatException e) {
                // 형식이 틀린 행은 건너뛴다
            }
        }
        return List.copyOf(words);
    }
}
