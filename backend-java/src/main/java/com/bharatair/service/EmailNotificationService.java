package com.bharatair.service;

import com.bharatair.config.AppProperties;
import com.bharatair.config.AppProperties.Smtp;
import jakarta.mail.internet.MimeMessage;
import java.util.Properties;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

/**
 * Sends SMTP price drop alert emails when SMTP credentials are configured in environment variables.
 */
@Service
public class EmailNotificationService {

    private final AppProperties appProperties;

    public EmailNotificationService(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    public record EmailResult(boolean sent, String errorMessage) {
    }

    public EmailResult sendEmailNotification(String toEmail, String subject, String body) {
        Smtp smtp = appProperties.getSmtp();
        String host = smtp.getHost();
        int port = smtp.getPort();
        String user = smtp.getUser();
        String password = smtp.getPassword();
        String from = smtp.getFrom().isEmpty() ? user : smtp.getFrom();

        if (host.isEmpty() || user.isEmpty() || password.isEmpty() || from.isEmpty()) {
            return new EmailResult(
                    false,
                    "SMTP email credentials not configured in backend environment (SMTP_HOST, SMTP_PORT, SMTP_USER, SMTP_PASSWORD, SMTP_FROM)."
            );
        }

        try {
            JavaMailSenderImpl sender = new JavaMailSenderImpl();
            sender.setHost(host);
            sender.setPort(port);
            sender.setUsername(user);
            sender.setPassword(password);

            Properties props = sender.getJavaMailProperties();
            props.put("mail.transport.protocol", "smtp");
            props.put("mail.smtp.auth", "true");
            props.put("mail.smtp.connectiontimeout", "15000");
            props.put("mail.smtp.timeout", "15000");
            props.put("mail.smtp.writetimeout", "15000");
            if (port == 465) {
                props.put("mail.smtp.ssl.enable", "true");
            } else {
                props.put("mail.smtp.starttls.enable", "true");
            }

            MimeMessage mimeMessage = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, "UTF-8");
            helper.setFrom(from);
            helper.setTo(toEmail);
            helper.setSubject(subject);
            helper.setText(body, false);

            sender.send(mimeMessage);
            return new EmailResult(true, null);
        } catch (Exception ex) {
            return new EmailResult(false, ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName());
        }
    }
}
