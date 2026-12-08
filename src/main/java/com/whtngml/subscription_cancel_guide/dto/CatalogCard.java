package com.whtngml.subscription_cancel_guide.dto;

import com.whtngml.subscription_cancel_guide.domain.Difficulty;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

public record CatalogCard(Long id, String slug, String name, Long logoId, String brandColor,
                          String category, Difficulty difficulty, BigDecimal minMonthlyKrw,
                          BigDecimal maxMonthlyKrw, String matchType, boolean suggestion, int score) {
    public String priceLabel() {
        if (minMonthlyKrw == null) return "가격 확인 필요";
        var format = NumberFormat.getIntegerInstance(Locale.KOREA);
        String min = format.format(minMonthlyKrw.setScale(0, RoundingMode.HALF_UP));
        String max = format.format(maxMonthlyKrw.setScale(0, RoundingMode.HALF_UP));
        return "월 " + min + (minMonthlyKrw.compareTo(maxMonthlyKrw) == 0 ? "" : "–" + max) + "원";
    }
    public String initial() { return name.substring(0, name.offsetByCodePoints(0, 1)); }
    public String difficultyClass() { return difficulty == null ? "unknown" : difficulty.name().toLowerCase(Locale.ROOT); }
    public String difficultyLabel() { return difficulty == null ? "난이도 확인 필요" : "해지 " + difficulty.getLabel(); }
}
