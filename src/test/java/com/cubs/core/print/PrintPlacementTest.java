package com.cubs.core.print;

import javafx.scene.image.ImageView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * How a printed page is placed on paper.
 *
 * <p>This is the arithmetic behind a field defect: an A4 bill printed from a machine whose printer
 * was set to Letter came out inset by about 3 cm on every side, because the page was fitted to the
 * printable area without anyone saying so. These tests pin the rule that replaced it — a document
 * printed on its own paper size is never rescaled, and a genuine mismatch is reported rather than
 * absorbed.</p>
 */
class PrintPlacementTest {

    private static final double POINTS_PER_MM = 72 / 25.4;
    private static final double A4_WIDTH = 595.28;
    private static final double A4_HEIGHT = 841.89;
    private static final double A5_LANDSCAPE_WIDTH = 595.28;
    private static final double A5_LANDSCAPE_HEIGHT = 419.53;
    private static final double LETTER_WIDTH = 612;
    private static final double LETTER_HEIGHT = 792;
    private static final double ONE_INCH = 72;

    @Test
    @DisplayName("An A4 document on A4 paper prints at actual size, never rescaled")
    void a4OnA4IsActualSize() {
        double printableWidth = A4_WIDTH - 2 * 5 * POINTS_PER_MM;
        double printableHeight = A4_HEIGHT - 2 * 5 * POINTS_PER_MM;

        var plan = DocumentPrinter.plan(A4_WIDTH, A4_HEIGHT,
                A4_WIDTH, A4_HEIGHT, printableWidth, printableHeight);

        assertThat(plan.exact()).isTrue();
        assertThat(plan.scale()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("An A4 document on Letter with one-inch margins is a reported mismatch, not a silent fit")
    void a4OnLetterWithOneInchMarginsIsReported() {
        double printableWidth = LETTER_WIDTH - 2 * ONE_INCH;
        double printableHeight = LETTER_HEIGHT - 2 * ONE_INCH;

        var plan = DocumentPrinter.plan(A4_WIDTH, A4_HEIGHT,
                LETTER_WIDTH, LETTER_HEIGHT, printableWidth, printableHeight);

        assertThat(plan.exact()).isFalse();
        assertThat(plan.scale()).isCloseTo(0.7697, within(0.001));
    }

    @Test
    @DisplayName("A half-page bill is landscape A5 and prints at actual size")
    void halfPageIsLandscapeA5() {
        var plan = DocumentPrinter.plan(A5_LANDSCAPE_WIDTH, A5_LANDSCAPE_HEIGHT,
                A5_LANDSCAPE_WIDTH, A5_LANDSCAPE_HEIGHT,
                A5_LANDSCAPE_WIDTH - 2 * 5 * POINTS_PER_MM,
                A5_LANDSCAPE_HEIGHT - 2 * 5 * POINTS_PER_MM);

        assertThat(plan.exact()).isTrue();
        assertThat(plan.scale()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("Paper larger than the document never enlarges it")
    void largerPaperDoesNotEnlarge() {
        double a5PortraitWidth = 419.53;
        double a5PortraitHeight = 595.28;

        var plan = DocumentPrinter.plan(a5PortraitWidth, a5PortraitHeight,
                A4_WIDTH, A4_HEIGHT,
                A4_WIDTH - 2 * 5 * POINTS_PER_MM, A4_HEIGHT - 2 * 5 * POINTS_PER_MM);

        assertThat(plan.exact()).isFalse();
        assertThat(plan.scale()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("Matching paper aligns the PDF to the paper edge despite asymmetric hardware margins")
    void matchingPaperOffsetsPrintableOrigin() {
        var plan = DocumentPrinter.plan(A4_WIDTH, A4_HEIGHT, A4_WIDTH, A4_HEIGHT,
                A4_WIDTH - 30, A4_HEIGHT - 40);
        var view = new ImageView();

        DocumentPrinter.place(view, plan, 12, 17);

        assertThat(view.getX()).isEqualTo(-12);
        assertThat(view.getY()).isEqualTo(-17);
    }

    @Test
    @DisplayName("A mismatched page stays inside the printable area")
    void mismatchedPaperStartsAtPrintableOrigin() {
        var plan = DocumentPrinter.plan(A4_WIDTH, A4_HEIGHT, LETTER_WIDTH, LETTER_HEIGHT,
                LETTER_WIDTH - 20, LETTER_HEIGHT - 30);
        var view = new ImageView();

        DocumentPrinter.place(view, plan, 8, 11);

        assertThat(view.getX()).isZero();
        assertThat(view.getY()).isZero();
    }

    @Test
    @DisplayName("A printer that cannot reach the page edge is still actual size")
    void hardwareMarginIsNotARescale() {
        double printableWidth = A4_WIDTH - 2 * 15 * POINTS_PER_MM;
        double printableHeight = A4_HEIGHT - 2 * 15 * POINTS_PER_MM;

        var plan = DocumentPrinter.plan(A4_WIDTH, A4_HEIGHT,
                A4_WIDTH, A4_HEIGHT, printableWidth, printableHeight);

        assertThat(plan.exact()).isTrue();
        assertThat(plan.scale()).isEqualTo(1.0);
        assertThat(plan.fits()).isFalse();
    }
}
