package com.keianluxandor.backend.admin;

// The admin dashboard's numbers. Money in cents of the store currency. "Today" is an Indian day (IST).
public record AdminSummary(
        long ordersToShip,
        long awaitingPayment,
        Total paidToday,
        Total last30Days,
        long activeDiamonds,
        long soldLast30Days,
        long openReturns,
        long newEnquiries,
        long refundsWaiting) {

    public record Total(long count, long totalPaise) {
    }
}
