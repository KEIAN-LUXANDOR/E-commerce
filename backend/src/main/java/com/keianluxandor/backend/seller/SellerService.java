package com.keianluxandor.backend.seller;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.keianluxandor.backend.auth.AccountService;
import com.keianluxandor.backend.auth.AuthService;
import com.keianluxandor.backend.auth.LoginRequest;
import com.keianluxandor.backend.common.ConflictException;
import com.keianluxandor.backend.common.ForbiddenException;
import com.keianluxandor.backend.common.UnauthorizedException;
import com.keianluxandor.backend.user.Role;
import com.keianluxandor.backend.user.User;
import com.keianluxandor.backend.user.UserRepository;
import com.keianluxandor.backend.user.UserStatus;

@Service
public class SellerService {

    private static final String EMAIL_TAKEN = "An account with this email already exists.";
    private static final String NOT_A_SELLER = "This is not a seller account. Please use the customer login.";

    private final UserRepository userRepository;
    private final SellerProfileRepository sellerProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;
    private final AccountService accountService;
    private final SellerEmailService sellerEmails;

    public SellerService(UserRepository userRepository,
                         SellerProfileRepository sellerProfileRepository,
                         PasswordEncoder passwordEncoder,
                         AuthService authService,
                         AccountService accountService,
                         SellerEmailService sellerEmails) {
        this.userRepository = userRepository;
        this.sellerProfileRepository = sellerProfileRepository;
        this.passwordEncoder = passwordEncoder;
        this.authService = authService;
        this.accountService = accountService;
        this.sellerEmails = sellerEmails;
    }

    // Creates the seller account (role SELLER) and the application (PENDING) together
    @Transactional
    public SellerResponse register(SellerRegisterRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Password is too long. Use fewer characters or fewer special symbols.");
        }

        if (userRepository.existsByEmailIgnoreCase(request.email())) {
            throw new ConflictException(EMAIL_TAKEN);
        }

        User user = User.newSeller(
                request.email(),
                passwordEncoder.encode(request.password()),
                request.fullName());

        User saved;
        try {
            saved = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Two sign-ups with the same email at the same moment; the database blocked one
            throw new ConflictException(EMAIL_TAKEN);
        }

        SellerProfile profile = sellerProfileRepository.save(new SellerProfile(
                saved.getId(),
                request.businessName(),
                request.phone(),
                request.country(),
                request.city(),
                request.gstNumber(),
                request.website(),
                request.about()));

        // Emails go out after the save succeeds; sign-up never fails because of email
        accountService.sendVerificationEmail(saved);
        sellerEmails.newApplication(saved, profile);

        return SellerResponse.from(saved, profile);
    }

    // Password check (with the same lock-out as customers), then: is it a seller, and approved?
    public User login(LoginRequest request) {
        User user = authService.login(request);

        if (user.getRole() != Role.SELLER) {
            throw new ForbiddenException("NOT_A_SELLER", NOT_A_SELLER);
        }

        SellerProfile profile = sellerProfileRepository.findById(user.getId())
                .orElseThrow(() -> new ForbiddenException("NOT_A_SELLER", NOT_A_SELLER));
        requireApproved(profile);

        return user;
    }

    // The logged-in seller's profile. Always read fresh, so a suspension works straight away.
    @Transactional(readOnly = true)
    public SellerResponse me(UUID userId) {
        User user = userRepository.findById(userId)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new UnauthorizedException("Please log in again."));

        SellerProfile profile = sellerProfileRepository.findById(userId)
                .orElseThrow(() -> new ForbiddenException("NOT_A_SELLER", NOT_A_SELLER));
        requireApproved(profile);

        return SellerResponse.from(user, profile);
    }

    // Every seller-only action must call this first
    @Transactional(readOnly = true)
    public void requireApprovedSeller(UUID userId) {
        SellerProfile profile = sellerProfileRepository.findById(userId)
                .orElseThrow(() -> new ForbiddenException("NOT_A_SELLER", NOT_A_SELLER));
        requireApproved(profile);
    }

    private static void requireApproved(SellerProfile profile) {
        switch (profile.getStatus()) {
            case APPROVED -> {
                // allowed
            }
            case PENDING -> throw new ForbiddenException("SELLER_PENDING",
                    "Your seller application is being reviewed. We will email you once it is approved.");
            case REJECTED -> throw new ForbiddenException("SELLER_REJECTED",
                    "Your seller application was not approved."
                    + (profile.getReviewNote() == null ? "" : " Reason: " + profile.getReviewNote()));
            case SUSPENDED -> throw new ForbiddenException("SELLER_SUSPENDED",
                    "Your seller account is suspended. Please contact support.");
        }
    }
}