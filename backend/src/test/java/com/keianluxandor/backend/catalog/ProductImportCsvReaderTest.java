package com.keianluxandor.backend.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class ProductImportCsvReaderTest {

    private static String read(byte[] bytes) throws IOException {
        try (Reader reader = ProductImportService.openCsv(new ByteArrayInputStream(bytes))) {
            StringBuilder out = new StringBuilder();
            int c;
            while ((c = reader.read()) != -1) {
                out.append((char) c);
            }
            return out.toString();
        }
    }

    @Test
    void skipsTheExcelByteOrderMark() throws IOException {
        byte[] csv = "\uFEFFsku,name\nKL-1,Oval\n".getBytes(StandardCharsets.UTF_8);
        assertThat(read(csv)).isEqualTo("sku,name\nKL-1,Oval\n");
    }

    @Test
    void keepsAFileWithoutByteOrderMarkUnchanged() throws IOException {
        byte[] csv = "sku,name\nKL-1,Oval\n".getBytes(StandardCharsets.UTF_8);
        assertThat(read(csv)).isEqualTo("sku,name\nKL-1,Oval\n");
    }

    @Test
    void handlesAnEmptyFile() throws IOException {
        assertThat(read(new byte[0])).isEmpty();
    }
}