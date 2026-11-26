package com.keianluxandor.backend.payment;

public enum PaymentStatus {
    CREATED,         // Razorpay order created, customer hasn't paid (yet)
    PAID,            // payment received and the order is paid
    REFUND_REQUIRED, // money received but the order couldn't take it: must be refunded (done automatically)
    REFUNDED,        // all of this payment's money has been returned
    FAILED           // the card or bank declined this attempt
}