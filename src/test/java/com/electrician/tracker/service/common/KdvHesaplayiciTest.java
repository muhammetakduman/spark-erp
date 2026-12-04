package com.electrician.tracker.service.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import com.electrician.tracker.dto.common.VatBreakdown;
import com.electrician.tracker.dto.common.VatBreakdown.VatRateAmount;
import com.electrician.tracker.service.common.KdvHesaplayici.Line;
import org.junit.jupiter.api.Test;

class KdvHesaplayiciTest {

    @Test
    void includedVatIsExtractedFromTheAmount() {
        VatBreakdown result = KdvHesaplayici.calculate(List.of(line("120.00", 20, true)));

        assertThat(result.excludingVat()).isEqualByComparingTo("100.00");
        assertThat(result.vatTotal()).isEqualByComparingTo("20.00");
        assertThat(result.includingVat()).isEqualByComparingTo("120.00");
    }

    @Test
    void excludedVatIsAddedOnTopOfTheAmount() {
        VatBreakdown result = KdvHesaplayici.calculate(List.of(line("100.00", 20, false)));

        assertThat(result.excludingVat()).isEqualByComparingTo("100.00");
        assertThat(result.vatTotal()).isEqualByComparingTo("20.00");
        assertThat(result.includingVat()).isEqualByComparingTo("120.00");
    }

    @Test
    void nullRateMeansNoVat() {
        VatBreakdown result = KdvHesaplayici.calculate(List.of(line("50.00", null, null)));

        assertThat(result.hasVat()).isFalse();
        assertThat(result.excludingVat()).isEqualByComparingTo("50.00");
        assertThat(result.vatTotal()).isEqualByComparingTo("0.00");
        assertThat(result.includingVat()).isEqualByComparingTo("50.00");
    }

    @Test
    void mixedRatesAreReportedPerRateInAscendingOrder() {
        VatBreakdown result = KdvHesaplayici.calculate(List.of(
                line("100.00", 20, false),
                line("110.00", 10, true),
                line("30.00", null, null)));

        assertThat(result.rates()).extracting(VatRateAmount::rate).containsExactly(10, 20);
        assertThat(result.rates().get(0).excludingVat()).isEqualByComparingTo("100.00");
        assertThat(result.rates().get(0).vatAmount()).isEqualByComparingTo("10.00");
        assertThat(result.rates().get(1).excludingVat()).isEqualByComparingTo("100.00");
        assertThat(result.rates().get(1).vatAmount()).isEqualByComparingTo("20.00");
        assertThat(result.excludingVat()).isEqualByComparingTo("230.00");
        assertThat(result.vatTotal()).isEqualByComparingTo("30.00");
        assertThat(result.includingVat()).isEqualByComparingTo("260.00");
    }

    @Test
    void linesAreGroupedByRateSoNoCentDifferenceAccumulates() {
        // Rounded line by line each 0,10 would give 0,08 + 0,02, summing to 0,24 + 0,06.
        VatBreakdown result = KdvHesaplayici.calculate(List.of(
                line("0.10", 20, true),
                line("0.10", 20, true),
                line("0.10", 20, true)));

        assertThat(result.excludingVat()).isEqualByComparingTo("0.25");
        assertThat(result.vatTotal()).isEqualByComparingTo("0.05");
        assertThat(result.includingVat()).isEqualByComparingTo("0.30");
    }

    @Test
    void missingIncludedFlagWithRateIsTreatedAsExcluded() {
        VatBreakdown result = KdvHesaplayici.calculate(List.of(line("100.00", 10, null)));

        assertThat(result.vatTotal()).isEqualByComparingTo("10.00");
        assertThat(result.includingVat()).isEqualByComparingTo("110.00");
    }

    @Test
    void linesWithoutAmountAreIgnored() {
        VatBreakdown result = KdvHesaplayici.calculate(List.of(new Line(null, 20, true)));

        assertThat(result.hasVat()).isFalse();
        assertThat(result.includingVat()).isEqualByComparingTo("0.00");
    }

    private static Line line(String amount, Integer rate, Boolean included) {
        return new Line(new BigDecimal(amount), rate, included);
    }

    // ---- The three ways a price can be marked ---------------------------------
    // The VAT selector offers "KDV yok", "KDV dahil" and "+ KDV ekle". Two of
    // them must leave the typed figure exactly as it is; only the third may
    // grow it, which is why it is the one that has to be pressed on purpose.

    @Test
    void withoutAVatRateThePriceStandsExactlyAsTyped() {
        VatBreakdown breakdown = KdvHesaplayici.calculate(
                List.of(new KdvHesaplayici.Line(new BigDecimal("1200"), null, null)));

        assertThat(breakdown.includingVat()).isEqualByComparingTo("1200.00");
        assertThat(breakdown.excludingVat()).isEqualByComparingTo("1200.00");
        assertThat(breakdown.vatTotal()).isEqualByComparingTo("0.00");
    }

    @Test
    void aVatInclusivePriceIsNotGrownByTheVatInsideIt() {
        VatBreakdown breakdown = KdvHesaplayici.calculate(
                List.of(new KdvHesaplayici.Line(new BigDecimal("1200"), 20, true)));

        // What the customer is charged is the figure that was typed.
        assertThat(breakdown.includingVat()).isEqualByComparingTo("1200.00");
        // The VAT is found inside it, not added to it.
        assertThat(breakdown.excludingVat()).isEqualByComparingTo("1000.00");
        assertThat(breakdown.vatTotal()).isEqualByComparingTo("200.00");
    }

    @Test
    void onlyAddingVatOnTopMakesTheChargeLargerThanTheTypedPrice() {
        VatBreakdown breakdown = KdvHesaplayici.calculate(
                List.of(new KdvHesaplayici.Line(new BigDecimal("1000"), 20, false)));

        assertThat(breakdown.excludingVat()).isEqualByComparingTo("1000.00");
        assertThat(breakdown.includingVat()).isEqualByComparingTo("1200.00");
    }

    @Test
    void theSameFigureMarkedIncludedAndAddedDifferByTheVat() {
        BigDecimal typed = new BigDecimal("1000");
        VatBreakdown included = KdvHesaplayici.calculate(
                List.of(new KdvHesaplayici.Line(typed, 20, true)));
        VatBreakdown added = KdvHesaplayici.calculate(
                List.of(new KdvHesaplayici.Line(typed, 20, false)));

        // Picking the wrong one of the two costs the customer a fifth of the
        // price, which is why the screen never chooses "added" on its own.
        assertThat(included.includingVat()).isEqualByComparingTo(typed);
        assertThat(added.includingVat()).isEqualByComparingTo("1200.00");
    }
}
