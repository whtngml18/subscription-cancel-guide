package com.whtngml.subscription_cancel_guide.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Getter @Setter
public class UsageRecordForm {
    @NotNull(message = "사용량을 기록할 달을 선택해 주세요.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate periodStart = LocalDate.now().withDayOfMonth(1);

    @NotNull(message = "월 이용 횟수를 입력해 주세요.")
    @Min(value = 0, message = "이용 횟수는 0 이상이어야 해요.")
    @Max(value = 10000, message = "이용 횟수는 10,000 이하로 입력해 주세요.")
    private Integer usageCount;
}
