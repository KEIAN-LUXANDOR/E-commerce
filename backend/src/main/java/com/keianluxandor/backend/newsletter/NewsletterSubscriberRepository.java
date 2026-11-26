package com.keianluxandor.backend.newsletter;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NewsletterSubscriberRepository extends JpaRepository<NewsletterSubscriber, UUID> {

    Optional<NewsletterSubscriber> findByEmailIgnoreCase(String email);

    Optional<NewsletterSubscriber> findByConfirmTokenHash(String confirmTokenHash);

    Optional<NewsletterSubscriber> findByUnsubscribeToken(String unsubscribeToken);
}
