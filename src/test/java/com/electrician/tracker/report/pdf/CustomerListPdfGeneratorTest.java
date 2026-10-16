package com.electrician.tracker.report.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import com.electrician.tracker.config.AppInfo;
import com.electrician.tracker.domain.settings.Company;
import com.electrician.tracker.dto.customer.CustomerExportRow;
import com.electrician.tracker.dto.customer.CustomerListExport;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

class CustomerListPdfGeneratorTest {

    private final CustomerListPdfGenerator generator = new CustomerListPdfGenerator(
            new PdfFooter(new AppInfo("Spark ERP", "2.9.2", "Şantiye takip", "Muhammet Akduman", 2026)));

    private final List<CustomerExportRow> rows = List.of(
            new CustomerExportRow("Isiklar Yapi AS", true, "0532 111 22 33", "Uskudar", "info@isiklar.com",
                    "9876543210", new BigDecimal("4170.00")),
            new CustomerExportRow("Sukru Gunes", false, "0555 444 33 22", "Kadikoy", null, null,
                    new BigDecimal("1390.00")));

    @Test
    void printsEveryCustomerWithTheBalanceTotal() throws Exception {
        CustomerListExport export = new CustomerListExport(rows, true, true, new BigDecimal("5560.00"),
                LocalDate.of(2026, 10, 15));
        Path file = Files.createTempFile("musteriler", ".pdf");

        generator.generate(export, company(), file);

        String text = firstPageOf(file);
        assertThat(text).contains("Isiklar Yapi AS").contains("Sukru Gunes").contains("0532 111 22 33");
        assertThat(text).contains("4.170,00").contains("1.390,00").contains("5.560,00");
        // The filter the list was showing is on the page, so a short list is not mistaken for the whole book.
        assertThat(text).contains("2");
        Files.deleteIfExists(file);
    }

    @Test
    void aUserWhoMayNotSeeMoneyGetsAPageWithoutAnyBalance() throws Exception {
        CustomerListExport masked = new CustomerListExport(rows, false, false, BigDecimal.ZERO,
                LocalDate.of(2026, 10, 15));
        Path file = Files.createTempFile("musteriler-yetkisiz", ".pdf");

        generator.generate(masked, company(), file);

        String text = firstPageOf(file);
        assertThat(text).contains("Isiklar Yapi AS");
        // Neither the column, nor a single figure, nor the total: nothing hints at a hidden number.
        assertThat(text).doesNotContain("4.170").doesNotContain("1.390").doesNotContain("5.560");
        Files.deleteIfExists(file);
    }

    private static Company company() {
        Company company = Company.empty();
        company.setName("Isiklar Elektrik Ltd");
        company.setPhone("0212 555 44 33");
        return company;
    }

    private static String firstPageOf(Path file) throws Exception {
        try (PdfReader reader = new PdfReader(Files.readAllBytes(file))) {
            return new PdfTextExtractor(reader).getTextFromPage(1);
        }
    }
}
