package com.whtngml.subscription_cancel_guide.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.Properties;

@Configuration
public class SmtpConfiguration {
    @Bean
    @Conditional(SmtpConfiguredCondition.class)
    JavaMailSender javaMailSender(Environment environment) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(environment.getProperty("SMTP_HOST"));
        sender.setPort(environment.getProperty("SMTP_PORT", Integer.class, 587));
        sender.setUsername(environment.getProperty("SMTP_USERNAME", ""));
        sender.setPassword(environment.getProperty("SMTP_PASSWORD", ""));
        sender.setDefaultEncoding("UTF-8");
        Properties properties = sender.getJavaMailProperties();
        properties.put("mail.smtp.auth", Boolean.toString(!sender.getUsername().isBlank()));
        boolean startTls = environment.getProperty("SMTP_STARTTLS", Boolean.class, true);
        properties.put("mail.smtp.starttls.enable", Boolean.toString(startTls));
        properties.put("mail.smtp.starttls.required", Boolean.toString(startTls));
        properties.put("mail.smtp.connectiontimeout", "10000");
        properties.put("mail.smtp.timeout", "10000");
        properties.put("mail.smtp.writetimeout", "10000");
        return sender;
    }
}
