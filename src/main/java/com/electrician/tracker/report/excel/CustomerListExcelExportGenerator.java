package com.electrician.tracker.report.excel;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.electrician.tracker.dto.customer.CustomerExportRow;
import com.electrician.tracker.dto.customer.CustomerListExport;
import com.electrician.tracker.ui.util.dialog.DialogUtil;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

/**
 * Writes the customer list to one sheet: a row per customer in the order the
 * screen showed them, the balance as a numeric cell so it can be summed, and
 * a total row at the bottom. A user who may not see receivables gets the
 * sheet without that column rather than an empty one.
 */
@Component
public class CustomerListExcelExportGenerator {

    private static final List<String> BASE_HEADER_KEYS = List.of("customer.field.name", "customer.field.phone",
            "customer.field.address", "customer.field.email", "customer.field.taxNo", "customer.field.state");
    private static final int OUTSTANDING_COLUMN = 6;

    public void export(CustomerListExport export, Path outputFile) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
                FileOutputStream out = new FileOutputStream(outputFile.toFile())) {
            Sheet sheet = workbook.createSheet(DialogUtil.message("customer.export.sheet"));
            List<String> headers = headers(export.withReceivables());
            writeHeader(sheet, headers);
            int rowIndex = 1;
            for (CustomerExportRow customer : export.rows()) {
                writeRow(sheet.createRow(rowIndex++), customer, export.withReceivables());
            }
            if (export.withReceivables() && !export.rows().isEmpty()) {
                writeTotal(sheet, rowIndex, export.outstandingTotal());
                ExcelFormatting.boldRows(sheet, List.of(rowIndex), OUTSTANDING_COLUMN);
            }
            if (export.withReceivables()) {
                ExcelFormatting.moneyColumns(sheet, OUTSTANDING_COLUMN);
            }
            for (int i = 0; i < headers.size(); i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<String> headers(boolean withReceivables) {
        List<String> keys = new ArrayList<>(BASE_HEADER_KEYS);
        if (withReceivables) {
            keys.add("customer.field.outstanding");
        }
        return keys.stream().map(DialogUtil::message).toList();
    }

    private void writeHeader(Sheet sheet, List<String> headers) {
        Row row = sheet.createRow(0);
        for (int i = 0; i < headers.size(); i++) {
            row.createCell(i).setCellValue(headers.get(i));
        }
        ExcelFormatting.header(sheet);
    }

    private void writeRow(Row row, CustomerExportRow customer, boolean withReceivables) {
        row.createCell(0).setCellValue(text(customer.name()));
        row.createCell(1).setCellValue(text(customer.phone()));
        row.createCell(2).setCellValue(text(customer.address()));
        row.createCell(3).setCellValue(text(customer.email()));
        row.createCell(4).setCellValue(text(customer.taxNo()));
        row.createCell(5).setCellValue(DialogUtil.message(customer.active()
                ? "common.state.active" : "common.state.inactive"));
        if (withReceivables) {
            setNumber(row, OUTSTANDING_COLUMN, customer.outstanding());
        }
    }

    /** "TOPLAM" under the names, with the sum under the balances. */
    private void writeTotal(Sheet sheet, int rowIndex, BigDecimal total) {
        Row row = sheet.createRow(rowIndex);
        row.createCell(0).setCellValue(DialogUtil.message("excel.row.total"));
        setNumber(row, OUTSTANDING_COLUMN, total);
    }

    private void setNumber(Row row, int column, BigDecimal value) {
        Cell cell = row.createCell(column);
        if (value == null) {
            cell.setBlank();
        } else {
            cell.setCellValue(value.doubleValue());
        }
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
