package com.cubs.reporting.export;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Writes an .xlsx file.
 *
 * <p>Shared by CUBS_06 (sales history) and CUBS_12 (audit trail), which the specification both
 * describe as "download the record as an Excel file or a PDF file". Keeping one writer means the
 * two exports behave the same way.</p>
 */
@Service
public class ExcelExporter {

    /** The specification's cap: "a maximum of 5,000 records per download". */
    public static final int MAX_ROWS = 5_000;

    /**
     * @param headers column titles, written as a bold header row
     * @param rows    cell values; String, Number, BigDecimal, LocalDate, LocalDateTime or null
     */
    public void write(Path target, String sheetName, List<String> headers, List<List<Object>> rows)
            throws IOException {

        if (rows.size() > MAX_ROWS) {
            throw new IllegalArgumentException(
                    "At most " + MAX_ROWS + " records may be exported; the filter returned " + rows.size() + ".");
        }

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet(sheetName == null || sheetName.isBlank() ? "Report" : sheetName);

            CellStyle headerStyle = workbook.createCellStyle();
            Font bold = workbook.createFont();
            bold.setBold(true);
            headerStyle.setFont(bold);

            CellStyle moneyStyle = workbook.createCellStyle();
            moneyStyle.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));

            Row headerRow = sheet.createRow(0);
            for (int column = 0; column < headers.size(); column++) {
                Cell cell = headerRow.createCell(column);
                cell.setCellValue(headers.get(column));
                cell.setCellStyle(headerStyle);
            }

            int rowIndex = 1;
            for (List<Object> values : rows) {
                Row row = sheet.createRow(rowIndex++);
                for (int column = 0; column < values.size(); column++) {
                    writeCell(row.createCell(column), values.get(column), moneyStyle);
                }
            }

            for (int column = 0; column < headers.size(); column++) {
                sheet.autoSizeColumn(column);
                sheet.setColumnWidth(column, Math.min(sheet.getColumnWidth(column) + 512, 20000));
            }

            try (OutputStream out = Files.newOutputStream(target)) {
                workbook.write(out);
            }
        }
    }

    private void writeCell(Cell cell, Object value, CellStyle moneyStyle) {
        if (value == null) {
            cell.setBlank();
            return;
        }
        if (value instanceof BigDecimal money) {
            cell.setCellValue(money.doubleValue());
            cell.setCellStyle(moneyStyle);
            return;
        }
        if (value instanceof Number number) {
            cell.setCellValue(number.doubleValue());
            return;
        }
        cell.setCellValue(String.valueOf(value));
    }
}
