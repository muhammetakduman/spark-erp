package com.electrician.tracker.report.excel;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.FileInputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import com.electrician.tracker.dto.customer.CustomerExportRow;
import com.electrician.tracker.dto.customer.CustomerListExport;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class CustomerListExcelExportGeneratorTest {

    private final CustomerListExcelExportGenerator generator = new CustomerListExcelExportGenerator();

    @Test
    void writesEveryCustomerWithItsBalanceAndATotalRow() throws Exception {
        CustomerListExport export = new CustomerListExport(List.of(
                new CustomerExportRow("Işıklar Yapı A.Ş.", true, "0532 111 22 33", "Üsküdar / İstanbul",
                        "info@isiklar.com", "9876543210", new BigDecimal("4170.00")),
                new CustomerExportRow("Şükrü Güneş", false, "0555 444 33 22", "Kadıköy", null, null, null)),
                true, false, new BigDecimal("4170.00"), LocalDate.of(2026, 10, 15));
        Path file = Files.createTempFile("musteriler", ".xlsx");

        generator.export(export, file);

        try (XSSFWorkbook workbook = new XSSFWorkbook(new FileInputStream(file.toFile()))) {
            Sheet sheet = workbook.getSheetAt(0);
            // Header, two customers, total row.
            assertThat(sheet.getLastRowNum()).isEqualTo(3);
            assertThat(sheet.getRow(0).getCell(6).getStringCellValue()).isEqualTo("Kalan Alacak");
            Row first = sheet.getRow(1);
            assertThat(first.getCell(0).getStringCellValue()).isEqualTo("Işıklar Yapı A.Ş.");
            assertThat(first.getCell(1).getStringCellValue()).isEqualTo("0532 111 22 33");
            assertThat(first.getCell(5).getStringCellValue()).isEqualTo("Aktif");
            // Numeric, so the user can sum the column in Excel.
            assertThat(first.getCell(6).getNumericCellValue()).isEqualTo(4170.00);
            Row second = sheet.getRow(2);
            // An inactive customer is still exported, marked as such; missing fields stay empty, not "null".
            assertThat(second.getCell(5).getStringCellValue()).isEqualTo("Pasif");
            assertThat(second.getCell(3).getStringCellValue()).isEmpty();
            Row total = sheet.getRow(3);
            assertThat(total.getCell(0).getStringCellValue()).isEqualTo("TOPLAM");
            assertThat(total.getCell(6).getNumericCellValue()).isEqualTo(4170.00);
        }
        Files.deleteIfExists(file);
    }

    @Test
    void aUserWhoMayNotSeeMoneyGetsNoBalanceColumnAtAll() throws Exception {
        CustomerListExport export = new CustomerListExport(List.of(
                new CustomerExportRow("Ahmet Yılmaz", true, "0500 000 00 00", null, null, null, null)),
                false, false, BigDecimal.ZERO, LocalDate.of(2026, 10, 15));
        Path file = Files.createTempFile("musteriler-yetkisiz", ".xlsx");

        generator.export(export, file);

        try (XSSFWorkbook workbook = new XSSFWorkbook(new FileInputStream(file.toFile()))) {
            Sheet sheet = workbook.getSheetAt(0);
            // Six columns and no total row: nothing hints at a hidden figure.
            assertThat(sheet.getRow(0).getLastCellNum()).isEqualTo((short) 6);
            assertThat(sheet.getLastRowNum()).isEqualTo(1);
            assertThat(sheet.getRow(1).getCell(6)).isNull();
        }
        Files.deleteIfExists(file);
    }
}
