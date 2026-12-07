package com.whtngml.subscription_cancel_guide.dto;

import com.whtngml.subscription_cancel_guide.domain.UserAlertPreference;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class UserAlertPreferenceForm {
    @Email(message = "이메일 주소를 확인해 주세요.")
    @Size(max = 320, message = "이메일 주소가 너무 길어요.")
    private String emailAddress;
    private boolean emailEnabled;
    @Min(1) @Max(7)
    private int reminderDays = 3;
    private boolean emailConsent;
    private boolean aiPlanAdviceEnabled;
    private boolean aiPlanAdviceConsent;

    public static UserAlertPreferenceForm from(UserAlertPreference preference) {
        UserAlertPreferenceForm form = new UserAlertPreferenceForm();
        form.setEmailAddress(preference.getEmailAddress());
        form.setEmailEnabled(preference.isEmailEnabled());
        form.setReminderDays(preference.getReminderDays());
        form.setEmailConsent(preference.isEmailEnabled());
        form.setAiPlanAdviceEnabled(preference.isAiPlanAdviceEnabled());
        form.setAiPlanAdviceConsent(preference.isAiPlanAdviceEnabled());
        return form;
    }
}
