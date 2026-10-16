package com.electrician.tracker.report.pdf;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

import com.electrician.tracker.domain.settings.Company;
import com.electrician.tracker.dto.customer.CustomerExportRow;
import com.electrician.tracker.dto.customer.CustomerListExport;
import com.electrician.tracker.ui.util.dialog.DialogUtil;
import com.electrician.tracker.ui.util.format.Bicimlendirici;
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

/**
 * "Müşteri Listesi": the customer book on paper, so the list survives a lost
 * computer. One row per customer with phone, address, tax number and what is
 * still owed, the company's own letterhead on top and a total at the end. The
 * balance column is left out entirely for a user who may not see money.
 */
@Component
public class CustomerListPdfGenerator {

    private static final float TITLE_SIZE = 15;
    private static final float TEXT_SIZE = 8.5f;
    private static final float SUBTITLE_SIZE = 8;
    private static final float MARGIN = 28;
    private static final float GAP = 8;
    private static final float PADDING = 4;
    private static final int HEADER_ROWS = 1;
    private static final float[] WIDTHS_WITH_MONEY = { 22, 13, 26, 15, 11, 13 };
    private static final float[] WIDTHS_WITHOUT_MONEY = { 26, 15, 32, 16, 11 };

    private final PdfFooter pdfFooter;

    public CustomerListPdfGenerator(PdfFooter pdfFooter) {
        this.pdfFooter = pdfFooter;
    }

    public void generate(CustomerListExport export, Company company, Path outputFile) {
        PdfStyle style = new PdfStyle(company);
        Document document = new Document(PageSize.A4, MARGIN, MARGIN, MARGIN, MARGIN);
        try (FileOutputStream out = new FileOutputStream(outputFile.toFile())) {
            pdfFooter.attachTo(PdfWriter.getInstance(document, out));
            document.open();
            if (company != null) {
                PdfCompanyHeader.add(document, company, style);
            }
            addTitle(document, style, export);
            if (export.rows().isEmpty()) {
                document.add(new Paragraph(DialogUtil.message("customerPdf.empty"), PdfStyle.regular(TEXT_SIZE)));
            } else {
                document.add(table(export, style));
                addTotal(document, export);
            }
            document.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (DocumentException e) {
            throw new IllegalStateException("Could not generate the customer list PDF", e);
        }
    }

    private void addTitle(Document document, PdfStyle style, CustomerListExport export) throws DocumentException {
        document.add(style.headingParagraph(DialogUtil.message("customerPdf.title"), TITLE_SIZE));
        String subtitle = DialogUtil.message("customerPdf.subtitle", String.valueOf(export.rows().size()),
                Bicimlendirici.date(export.exportedOn()));
        if (export.debtorsOnly()) {
            subtitle = subtitle + "  ·  " + DialogUtil.message("customerPdf.debtorsOnly");
        }
        Paragraph line = new Paragraph(subtitle, PdfStyle.muted(SUBTITLE_SIZE));
        line.setSpacingAfter(GAP);
        document.add(line);
    }

    private PdfPTable table(CustomerListExport export, PdfStyle style) throws DocumentException {
        boolean money = export.withReceivables();
        PdfPTable table = new PdfPTable(money ? WIDTHS_WITH_MONEY : WIDTHS_WITHOUT_MONEY);
        table.setWidthPercentage(100);
        table.setHeaderRows(HEADER_ROWS);
        addHeader(table, style, money);
        int rowIndex = 0;
        for (CustomerExportRow customer : export.rows()) {
            addRow(table, customer, money, rowIndex++);
        }
        return table;
    }

    private void addHeader(PdfPTable table, PdfStyle style, boolean money) {
        table.addCell(style.headerCell(DialogUtil.message("customer.field.name"), TEXT_SIZE,
                Element.ALIGN_LEFT, PADDING));
        table.addCell(style.headerCell(DialogUtil.message("customer.field.phone"), TEXT_SIZE,
                Element.ALIGN_LEFT, PADDING));
        table.addCell(style.headerCell(DialogUtil.message("customer.field.address"), TEXT_SIZE,
                Element.ALIGN_LEFT, PADDING));
        table.addCell(style.headerCell(DialogUtil.message("customer.field.email"), TEXT_SIZE,
                Element.ALIGN_LEFT, PADDING));
        table.addCell(style.headerCell(DialogUtil.message("customer.field.taxNo"), TEXT_SIZE,
                Element.ALIGN_LEFT, PADDING));
        if (money) {
            table.addCell(style.headerCell(DialogUtil.message("customer.field.outstanding"), TEXT_SIZE,
                    Element.ALIGN_RIGHT, PADDING));
        }
    }

    private void addRow(PdfPTable table, CustomerExportRow customer, boolean money, int rowIndex) {
        Font font = PdfStyle.regular(TEXT_SIZE);
        table.addCell(PdfStyle.bodyCell(nameWithState(customer), font, Element.ALIGN_LEFT, rowIndex, PADDING));
        table.addCell(PdfStyle.bodyCell(customer.phone(), font, Element.ALIGN_LEFT, rowIndex, PADDING));
        table.addCell(PdfStyle.bodyCell(customer.address(), font, Element.ALIGN_LEFT, rowIndex, PADDING));
        table.addCell(PdfStyle.bodyCell(customer.email(), font, Element.ALIGN_LEFT, rowIndex, PADDING));
        table.addCell(PdfStyle.bodyCell(customer.taxNo(), font, Element.ALIGN_LEFT, rowIndex, PADDING));
        if (money) {
            table.addCell(PdfStyle.bodyCell(Bicimlendirici.money(customer.outstanding()), font,
                    Element.ALIGN_RIGHT, rowIndex, PADDING));
        }
    }

    /** The receivables added up, so the page can be checked at a glance. */
    private void addTotal(Document document, CustomerListExport export) throws DocumentException {
        if (!export.withReceivables()) {
            return;
        }
        PdfPTable totals = new PdfPTable(new float[] { 70, 30 });
        totals.setWidthPercentage(100);
        Font bold = PdfStyle.bold(TEXT_SIZE);
        totals.addCell(PdfStyle.grandTotalCell(DialogUtil.message("customerPdf.total"), bold,
                Element.ALIGN_RIGHT, PADDING));
        totals.addCell(PdfStyle.grandTotalCell(Bicimlendirici.money(export.outstandingTotal()), bold,
                Element.ALIGN_RIGHT, PADDING));
        document.add(totals);
    }

    private static String nameWithState(CustomerExportRow customer) {
        return customer.active() ? customer.name() : DialogUtil.message("common.inactiveName", customer.name());
    }
}
