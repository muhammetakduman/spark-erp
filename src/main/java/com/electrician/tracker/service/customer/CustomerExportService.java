package com.electrician.tracker.service.customer;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.electrician.tracker.domain.customer.Customer;
import com.electrician.tracker.dto.customer.CustomerExportRow;
import com.electrician.tracker.dto.customer.CustomerListExport;
import com.electrician.tracker.report.excel.CustomerListExcelExportGenerator;
import com.electrician.tracker.report.pdf.CustomerListPdfGenerator;
import com.electrician.tracker.service.job.JobSummaryService;
import com.electrician.tracker.service.settings.CompanyService;
import com.electrician.tracker.service.user.AccessControl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes the customer list to a file the user keeps outside the programme —
 * the point being that the customer book is not lost with the computer. The
 * rows are the ones the screen was showing, so a filtered list exports
 * filtered. Receivables are read here rather than taken from the screen, so a
 * user who may not see money cannot export it either.
 */
@Service
public class CustomerExportService {

    private final JobSummaryService jobSummaryService;
    private final CompanyService companyService;
    private final AccessControl accessControl;
    private final CustomerListExcelExportGenerator excelGenerator;
    private final CustomerListPdfGenerator pdfGenerator;

    public CustomerExportService(JobSummaryService jobSummaryService, CompanyService companyService,
            AccessControl accessControl, CustomerListExcelExportGenerator excelGenerator,
            CustomerListPdfGenerator pdfGenerator) {
        this.jobSummaryService = jobSummaryService;
        this.companyService = companyService;
        this.accessControl = accessControl;
        this.excelGenerator = excelGenerator;
        this.pdfGenerator = pdfGenerator;
    }

    @Transactional(readOnly = true)
    public void exportExcel(List<Customer> shown, boolean debtorsOnly, Path outputFile) {
        excelGenerator.export(build(shown, debtorsOnly), outputFile);
    }

    @Transactional(readOnly = true)
    public void exportPdf(List<Customer> shown, boolean debtorsOnly, Path outputFile) {
        pdfGenerator.generate(build(shown, debtorsOnly), companyService.get(), outputFile);
    }

    private CustomerListExport build(List<Customer> shown, boolean debtorsOnly) {
        boolean withReceivables = accessControl.canViewFinancials();
        Map<Long, BigDecimal> outstanding = withReceivables ? jobSummaryService.outstandingByCustomer() : Map.of();
        List<CustomerExportRow> rows = shown.stream()
                .map(customer -> new CustomerExportRow(customer.getName(), customer.isActive(), customer.getPhone(),
                        customer.getAddress(), customer.getEmail(), customer.getTaxNo(),
                        outstanding.get(customer.getId())))
                .toList();
        BigDecimal total = rows.stream()
                .map(CustomerExportRow::outstanding)
                .filter(value -> value != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CustomerListExport(rows, withReceivables, debtorsOnly, total, LocalDate.now());
    }
}
