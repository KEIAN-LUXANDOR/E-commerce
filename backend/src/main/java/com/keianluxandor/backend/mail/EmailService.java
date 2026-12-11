package com.keianluxandor.backend.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;
    private final String from;
    private final String replyTo;
    private final boolean enabled;

    public EmailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${app.mail.from:no-reply@localhost}") String from,
            @Value("${app.mail.reply-to:}") String replyTo,
            @Value("${app.mail.enabled:true}") boolean enabled) {

        this.mailSender = mailSenderProvider.getIfAvailable();
        this.from = from;
        this.replyTo = replyTo;
        this.enabled = enabled;
    }

    // Runs in the background. A failure is logged, never shown to the customer.
    // The email body (which contains the secret link) is never logged.
    @Async
    public void send(String to, String subject, String text) {

        if (!enabled) {
            log.debug("Email sending is disabled. Skipping: {}", subject);
            return;
        }

        if (mailSender == null) {
            log.warn("Email sending is enabled, but no mail sender is configured.");
            return;
        }

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            // Customer replies go to the shop's real mailbox, not to the no-reply address
            if (replyTo != null && !replyTo.isBlank()) {
                message.setReplyTo(replyTo);
            }
            message.setTo(to);
            message.setSubject(subject);
            message.setText(text);

            mailSender.send(message);
            log.info("Email sent: \"{}\"", subject);

        } catch (Exception e) {
            log.warn("Could not send email \"{}\": {}", subject, e.getMessage());
        }
    }
}