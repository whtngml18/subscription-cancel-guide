package com.whtngml.subscription_cancel_guide.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;

@Service
public class EmailNotificationSender {
    private final org.springframework.beans.factory.ObjectProvider<JavaMailSender> senders;
    private final Environment environment;
    private final boolean enabled;

    public EmailNotificationSender(org.springframework.beans.factory.ObjectProvider<JavaMailSender> senders,
                                   Environment environment,
                                   @Value("${app.notifications.email.enabled:false}") boolean enabled) {
        this.senders = senders;
        this.environment = environment;
        this.enabled = enabled;
    }

    public boolean isReady() { return enabled && senders.getIfAvailable() != null; }

    public void send(String recipient, String serviceName, BigDecimal amount, LocalDate billingDate) {
        JavaMailSender sender = senders.getIfAvailable();
        if (!enabled || sender == null) throw new IllegalStateException("이메일 발송 설정이 준비되지 않았어요.");
        SimpleMailMessage mail = new SimpleMailMessage();
        String from = fromAddress();
        if (from != null) mail.setFrom(from);
        mail.setTo(recipient);
        mail.setSubject("[구독 안내도] " + serviceName + " 결제 예정 알림");
        mail.setText(serviceName + " 구독 결제가 " + billingDate + "에 예정되어 있습니다.\n"
                + "등록한 월 환산 금액: " + amount.stripTrailingZeros().toPlainString() + "원\n\n"
                + "내 구독에서 결제일과 구독 정보를 확인할 수 있습니다.");
        sender.send(mail);
    }

    public void sendTest(String recipient) {
        JavaMailSender sender = senders.getIfAvailable();
        if (!enabled || sender == null) throw new IllegalStateException("이메일 발송 설정이 준비되지 않았어요.");
        SimpleMailMessage mail = new SimpleMailMessage();
        String from = fromAddress();
        if (from != null) mail.setFrom(from);
        mail.setTo(recipient);
        mail.setSubject("[구독 안내도] 이메일 알림 테스트");
        mail.setText("이 메일은 구독 안내도 이메일 알림 설정을 확인하기 위한 테스트 메일입니다.\n"
                + "앞으로 결제 알림을 받으려면 내 정보에서 수신 여부와 이메일 주소를 관리해 주세요.");
        sender.send(mail);
    }

    private String fromAddress() {
        String from = environment.getProperty("MAIL_FROM");
        if (from == null || from.isBlank()) from = environment.getProperty("SMTP_USERNAME");
        return from == null || from.isBlank() ? null : from;
    }
}
