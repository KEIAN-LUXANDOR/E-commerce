package com.keianluxandor.backend.invoice;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class InvoiceAmountInWordsTest {

    @Test
    void wholeDollars() {
        assertThat(InvoicePdfService.amountInWords(65000, "USD")).isEqualTo("Six hundred fifty US dollars only");
    }

    @Test
    void dollarsAndCents() {
        assertThat(InvoicePdfService.amountInWords(125050, "USD"))
                .isEqualTo("One thousand two hundred fifty US dollars and fifty cents only");
    }

    @Test
    void oneDollar() {
        assertThat(InvoicePdfService.amountInWords(100, "USD")).isEqualTo("One US dollar only");
    }

    @Test
    void largeAmount() {
        assertThat(InvoicePdfService.amountInWords(2_345_678_00L, "USD"))
                .isEqualTo("Two million three hundred forty-five thousand six hundred seventy-eight US dollars only");
    }
}