package com.whtngml.subscription_cancel_guide.dto;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OnboardingAlertForm {
    @Email(message = "이메일 주소를 확인해 주세요.")
    @Size(max = 320, message = "이메일 주소가 너무 길어요.")
    private String emailAddress;
    private boolean emailEnabled;
    private boolean emailConsent;
    @Min(1) @Max(7)
    private int reminderDays = 3;

    public static OnboardingAlertForm forAccount(AppUser account) {
        OnboardingAlertForm form = new OnboardingAlertForm();
        form.setEmailAddress(account.getEmail());
        return form;
    }
}
