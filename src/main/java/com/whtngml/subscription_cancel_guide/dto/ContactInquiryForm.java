package com.whtngml.subscription_cancel_guide.dto;

import com.whtngml.subscription_cancel_guide.domain.ContactCategory;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class ContactInquiryForm {
    @NotNull(message = "문의 유형을 선택해 주세요.")
    private ContactCategory category = ContactCategory.SITE;
    @NotBlank(message = "답변받을 이메일을 입력해 주세요.")
    @Email(message = "이메일 주소를 확인해 주세요.")
    @Size(max = 320)
    private String replyEmail;
    @NotBlank(message = "제목을 입력해 주세요.")
    @Size(max = 120, message = "제목은 120자까지 입력할 수 있어요.")
    private String subject;
    @NotBlank(message = "문의 내용을 입력해 주세요.")
    @Size(max = 5000, message = "문의 내용은 5,000자까지 입력할 수 있어요.")
    private String message;
}
