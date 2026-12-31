package com.buybeacon.backend.service;

import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class ProductFile {

    static final int MAX_ROWS = 2_000;
    static final int MAX_BYTES = 1_000_000;

    private static final String NAME = "nume";
    private static final String CATEGORY = "categorie";
    private static final String STOCK = "stoc";
    private static final Set<String> COLUMNS = Set.of(NAME, CATEGORY, STOCK);
    private static final String BYTE_ORDER_MARK = "\uFEFF";

    private ProductFile() {
    }

    static List<Row> read(InputStream file) {
        String text = decode(file);
        String header = text.lines().findFirst().orElse("");
        char delimiter = header.contains(",") && !header.contains(";") ? ',' : ';';
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setDelimiter(delimiter)
                .setIgnoreEmptyLines(false)
                .get();
        try (CSVParser parser = CSVParser.parse(text, format)) {
            return toRows(parser.getRecords());
        } catch (IOException | UncheckedIOException e) {
            throw invalid("A quoted value is not closed or is followed by other characters.");
        }
    }

    static String write(List<Row> rows) {
        CSVFormat format = CSVFormat.DEFAULT.builder().setDelimiter(';').setHeader(NAME, CATEGORY, STOCK).get();
        StringWriter text = new StringWriter().append(BYTE_ORDER_MARK);
        try (CSVPrinter printer = new CSVPrinter(text, format)) {
            for (Row row : rows) {
                printer.printRecord(row.name(), row.category(), row.stock());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return text.toString();
    }

    private static String decode(InputStream file) {
        try {
            byte[] content = file.readNBytes(MAX_BYTES + 1);
            if (content.length > MAX_BYTES) {
                throw new ApiException(ErrorCode.PRODUCT_FILE_TOO_LARGE,
                        "The product file must have at most " + MAX_BYTES + " bytes.");
            }
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString();
            return text.startsWith(BYTE_ORDER_MARK) ? text.substring(1) : text;
        } catch (CharacterCodingException e) {
            throw new ApiException(ErrorCode.PRODUCT_FILE_NOT_UTF8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<Row> toRows(List<CSVRecord> records) {
        if (records.isEmpty()) {
            throw invalid("The product file is empty. Send it with the content type text/csv.");
        }
        List<String> columns = columns(values(records.getFirst()));
        List<Row> rows = new ArrayList<>();
        for (CSVRecord record : records.subList(1, records.size())) {
            List<String> values = values(record);
            if (!values.stream().allMatch(String::isEmpty)) {
                rows.add(toRow(record.getRecordNumber(), values, columns));
            }
        }
        if (rows.size() > MAX_ROWS) {
            throw new ApiException(ErrorCode.PRODUCT_FILE_TOO_LARGE,
                    "The product file must have at most " + MAX_ROWS + " products.");
        }
        return rows;
    }

    private static List<String> values(CSVRecord record) {
        return record.stream().map(ProductNames::clean).toList();
    }

    private static List<String> columns(List<String> header) {
        List<String> columns = new ArrayList<>(header.stream().map(ProductNames::normalize).toList());
        while (!columns.isEmpty() && columns.getLast().isEmpty()) {
            columns.removeLast();
        }
        if (!columns.contains(NAME) || !COLUMNS.containsAll(columns)
                || new HashSet<>(columns).size() != columns.size()) {
            throw invalid("The first row must name the columns: nume, categorie, stoc. Only nume is required.");
        }
        return columns;
    }

    private static Row toRow(long number, List<String> values, List<String> columns) {
        boolean tooManyValues = values.stream().skip(columns.size()).anyMatch(value -> !value.isEmpty());
        return new Row(number, value(values, columns, NAME), value(values, columns, CATEGORY),
                value(values, columns, STOCK), tooManyValues);
    }

    private static String value(List<String> values, List<String> columns, String column) {
        int index = columns.indexOf(column);
        return index < 0 || index >= values.size() ? "" : values.get(index);
    }

    private static ApiException invalid(String message) {
        return new ApiException(ErrorCode.INVALID_PRODUCT_FILE, message);
    }

    record Row(long number, String name, String category, String stock, boolean tooManyValues) {
    }
}
