package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.domain.UserAlertPreference;
import com.whtngml.subscription_cancel_guide.dto.UserAlertPreferenceForm;
import com.whtngml.subscription_cancel_guide.repository.UserAlertPreferenceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAlertPreferenceService {
    private final UserAlertPreferenceRepository preferences;

    public UserAlertPreferenceService(UserAlertPreferenceRepository preferences) { this.preferences = preferences; }

    @Transactional(readOnly = true)
    public UserAlertPreferenceForm formFor(AppUser owner) {
        return preferences.findByOwner_Id(owner.getId()).map(UserAlertPreferenceForm::from).orElseGet(() -> {
            UserAlertPreferenceForm form = new UserAlertPreferenceForm();
            form.setEmailAddress(owner.getEmail());
            return form;
        });
    }

    @Transactional
    public void save(AppUser owner, UserAlertPreferenceForm form) {
        UserAlertPreference preference = preferences.findByOwner_Id(owner.getId())
                .orElseGet(() -> new UserAlertPreference(owner));
        preference.updateEmail(clean(form.getEmailAddress()), form.isEmailEnabled(), form.getReminderDays());
        preference.updateAiConsent(form.isAiPlanAdviceEnabled());
        preferences.save(preference);
    }

    @Transactional(readOnly = true)
    public boolean hasPreference(AppUser owner) {
        return preferences.findByOwner_Id(owner.getId()).isPresent();
    }

    @Transactional
    public void saveEmail(AppUser owner, String emailAddress, boolean emailEnabled, int reminderDays) {
        UserAlertPreference preference = preferences.findByOwner_Id(owner.getId())
                .orElseGet(() -> new UserAlertPreference(owner));
        preference.updateEmail(clean(emailAddress), emailEnabled, reminderDays);
        preferences.save(preference);
    }

    @Transactional(readOnly = true)
    public boolean aiPlanAdviceEnabled(AppUser owner) {
        return preferences.findByOwner_Id(owner.getId()).map(UserAlertPreference::isAiPlanAdviceEnabled).orElse(false);
    }

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
