package com.keianluxandor.backend.admin;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.keianluxandor.backend.user.User;

// Read access to customer accounts, for the admin screens
public interface AdminUserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {
}
