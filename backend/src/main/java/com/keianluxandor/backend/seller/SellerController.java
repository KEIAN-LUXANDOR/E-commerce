package com.keianluxandor.backend.seller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.keianluxandor.backend.auth.AuthUser;
import com.keianluxandor.backend.auth.LoginRequest;
import com.keianluxandor.backend.auth.SessionLogin;
import com.keianluxandor.backend.user.User;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/seller")
public class SellerController {

    private final SellerService sellerService;
    private final SessionLogin sessionLogin;

    public SellerController(SellerService sellerService, SessionLogin sessionLogin) {
        this.sellerService = sellerService;
        this.sessionLogin = sessionLogin;
    }

    // Public: apply to become a seller. The application starts as PENDING.
    @PostMapping("/register")
    public ResponseEntity<SellerResponse> register(@Valid @RequestBody SellerRegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(sellerService.register(request));
    }

    // Public: only approved sellers get logged in. Others get 403 with a "code" saying why.
    @PostMapping("/login")
    public SellerResponse login(@Valid @RequestBody LoginRequest body,
                                HttpServletRequest request,
                                HttpServletResponse response) {
        User user = sellerService.login(body);
        sessionLogin.start(user, request, response);
        return sellerService.me(user.getId());
    }

    // Approved sellers only
    @GetMapping("/me")
    public SellerResponse me(@AuthenticationPrincipal AuthUser authUser) {
        return sellerService.me(authUser.id());
    }
}