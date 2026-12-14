package com.keianluxandor.backend.seller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.keianluxandor.backend.auth.AccountEmailBudget;
import com.keianluxandor.backend.mail.EmailService;
import com.keianluxandor.backend.user.User;

// Emails about seller applications. All are sent only after the database change is saved.
@Service
public class SellerEmailService {

    private static final Logger log = LoggerFactory.getLogger(SellerEmailService.class);

    private final EmailService emailService;
    private final AccountEmailBudget emailBudget;
    private final String frontendUrl;
    private final String shopInbox;

    public SellerEmailService(EmailService emailService,
                              AccountEmailBudget emailBudget,
                              @Value("${app.frontend-url}") String frontendUrl,
                              @Value("${app.mail.reply-to:}") String shopInbox) {
        this.emailService = emailService;
        this.emailBudget = emailBudget;
        this.frontendUrl = frontendUrl;
        this.shopInbox = shopInbox;
    }

    // To the shop's own inbox, so someone knows a new application is waiting
    public void newApplication(User seller, SellerProfile profile) {
        if (shopInbox == null || shopInbox.isBlank()) {
            return;
        }
        // Same hourly budget as sign-up emails, so fake sign-ups can't flood the inbox
        if (!emailBudget.tryUse()) {
            log.warn("Hourly limit for account emails reached: new seller notice not sent");
            return;
        }
        sendAfterSave(shopInbox, "New seller application: " + oneLine(profile.getBusinessName()),
                "A new seller has applied and is waiting for review.\n\n"
                + "Business: " + profile.getBusinessName() + "\n"
                + "Contact: " + seller.getFullName() + " <" + seller.getEmail() + ">\n"
                + "Phone: " + profile.getContactPhone() + "\n"
                + "Country: " + profile.getCountry() + "\n\n"
                + "Review it in the admin panel: " + frontendUrl + "/admin/sellers\n");
    }

    public void approved(User seller) {
        sendAfterSave(seller.getEmail(), "Your seller account is approved",
                "Hello " + seller.getFullName() + ",\n\n"
                + "Good news: your seller account has been approved. You can now log in here:\n"
                + frontendUrl + "/seller/login\n\n"
                + "Keian Luxandor");
    }

    public void rejected(User seller, String reason) {
        sendAfterSave(seller.getEmail(), "About your seller application",
                "Hello " + seller.getFullName() + ",\n\n"
                + "Thank you for applying to sell with us. Unfortunately we cannot approve your application at this time.\n\n"
                + "Reason: " + reason + "\n\n"
                + "If you have questions, reply to this email.\n\n"
                + "Keian Luxandor");
    }

    public void suspended(User seller, String reason) {
        sendAfterSave(seller.getEmail(), "Your seller account is suspended",
                "Hello " + seller.getFullName() + ",\n\n"
                + "Your seller account has been suspended, so you cannot log in as a seller for now.\n\n"
                + "Reason: " + reason + "\n\n"
                + "If you think this is a mistake, reply to this email.\n\n"
                + "Keian Luxandor");
    }

    // A subject must be a single line (blocks email header injection)
    private static String oneLine(String text) {
        return text == null ? "" : text.replaceAll("[\\r\\n]+", " ").trim();
    }

    private void sendAfterSave(String to, String subject, String text) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    emailService.send(to, subject, text);
                }
            });
        } else {
            emailService.send(to, subject, text);
        }
    }
}