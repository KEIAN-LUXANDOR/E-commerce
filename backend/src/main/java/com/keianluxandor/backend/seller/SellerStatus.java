package com.keianluxandor.backend.seller;

public enum SellerStatus {
    PENDING,    // applied, waiting for the admin
    APPROVED,   // can log in and use the seller area
    REJECTED,   // admin said no (reason in review_note)
    SUSPENDED   // was approved, now blocked by the admin
}