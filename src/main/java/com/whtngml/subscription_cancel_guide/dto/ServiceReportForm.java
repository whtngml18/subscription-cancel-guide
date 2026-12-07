package com.whtngml.subscription_cancel_guide.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.validator.constraints.URL;

@Getter
@Setter
public class ServiceReportForm {
    @NotBlank(message = "서비스 이름을 입력해 주세요.")
    @Size(max = 100, message = "서비스 이름은 100자까지 입력할 수 있어요.")
    private String serviceName;

    @URL(regexp = "(?i)https?://.+", message = "http:// 또는 https://로 시작하는 사이트 주소를 입력해 주세요.")
    @Size(max = 500, message = "사이트 주소는 500자까지 입력할 수 있어요.")
    private String officialUrl;

    @Size(max = 2000, message = "추가 설명은 2,000자까지 입력할 수 있어요.")
    private String details;

    @NotBlank(message = "답변받을 이메일을 입력해 주세요.")
    @Email(message = "이메일 주소를 확인해 주세요.")
    @Size(max = 320, message = "이메일 주소는 320자까지 입력할 수 있어요.")
    private String replyEmail;
}
