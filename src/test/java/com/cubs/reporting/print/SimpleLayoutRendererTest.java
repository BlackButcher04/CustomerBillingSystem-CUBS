package com.cubs.reporting.print;

import com.cubs.reporting.template.PaperSize;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The row budget of the simple trade layouts, without needing a database or a PDF. */
class SimpleLayoutRendererTest {

    @Test
    @DisplayName("A4 portrait simple layouts always print at least twenty item rows")
    void reservesTwentyRowsOnA4Portrait() {
        assertThat(SimpleLayoutRenderer.itemRowCount(0, PaperSize.A4, false)).isEqualTo(20);
        assertThat(SimpleLayoutRenderer.itemRowCount(2, PaperSize.A4, false)).isEqualTo(20);
        assertThat(SimpleLayoutRenderer.itemRowCount(20, PaperSize.A4, false)).isEqualTo(20);
    }

    @Test
    @DisplayName("A document with more than twenty lines keeps every line")
    void keepsMoreThanTwentyRows() {
        assertThat(SimpleLayoutRenderer.itemRowCount(25, PaperSize.A4, false)).isEqualTo(25);
    }

    @Test
    @DisplayName("Half-page and receipt layouts print only their real rows")
    void doesNotPadHalfPageOrOtherPaper() {
        assertThat(SimpleLayoutRenderer.itemRowCount(2, PaperSize.A5, true)).isEqualTo(2);
        assertThat(SimpleLayoutRenderer.itemRowCount(2, PaperSize.A4, true)).isEqualTo(2);
        assertThat(SimpleLayoutRenderer.itemRowCount(2, PaperSize.A5, false)).isEqualTo(2);
    }
}
