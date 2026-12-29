package com.example.demo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final Logger logger = LoggerFactory.getLogger(EmailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final Environment environment;

    @Value("${spring.mail.host:}")
    private String mailHost;

    @Value("${app.mail.from:}")
    private String mailFrom;

    public EmailService(ObjectProvider<JavaMailSender> mailSenderProvider, Environment environment) {
        this.mailSenderProvider = mailSenderProvider;
        this.environment = environment;
    }

    public void sendPasswordResetCode(String toEmail, String resetCode) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();

        if (sender == null || mailHost == null || mailHost.isBlank()) {
            if (environment.acceptsProfiles(Profiles.of("dev"))) {
                logger.warn("[DEV ONLY - SMTP NOT CONFIGURED] Password reset code for {} is: {}", toEmail, resetCode);
                return;
            }
            logger.error("SMTP is not configured (MAIL_HOST missing). Cannot send password reset email.");
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        if (mailFrom != null && !mailFrom.isBlank()) {
            message.setFrom(mailFrom);
        }
        message.setTo(toEmail);
        message.setSubject("DevTrack AI — Your Password Reset Code");
        message.setText(
                "Hi,\n\n"
                        + "We received a request to reset your DevTrack AI password.\n\n"
                        + "Your 6-digit verification code is: " + resetCode + "\n\n"
                        + "This code expires in 15 minutes. If you did not request this, you can safely ignore this email.\n\n"
                        + "— DevTrack AI"
        );

        sender.send(message);
    }
}
