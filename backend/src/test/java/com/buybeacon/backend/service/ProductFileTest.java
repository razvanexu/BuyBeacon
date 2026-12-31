package com.buybeacon.backend.service;

import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.service.ProductFile.Row;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class ProductFileTest {

    @Test
    void readsAFileSavedByASpreadsheet() {
        assertThat(read("\uFEFFNume;Categorie;Stoc;;\r\n Pâine albă ;Pâine și chifle;12;;\r\n;;;;\r\n\"Bec; 9W\";;;;\r\n"))
                .containsExactly(
                        new Row(2, "Pâine albă", "Pâine și chifle", "12", false),
                        new Row(4, "Bec; 9W", "", "", false));
    }

    @Test
    void readsCommasColumnsInAnyOrderAndShortRows() {
        assertThat(read("stoc,nume\n3,\"Lapte Zuzu 3,5%\"\n\n0,Televizor 43\"\n5"))
                .containsExactly(
                        new Row(2, "Lapte Zuzu 3,5%", "", "3", false),
                        new Row(4, "Televizor 43\"", "", "0", false),
                        new Row(5, "", "", "5", false));
    }

    @Test
    void commasStayInTheNameWhenItIsTheOnlyColumn() {
        assertThat(read("nume\nLapte Zuzu 3,5% 1L\nLapte 3,\n\"Unt, 82%\"")).extracting(Row::name)
                .containsExactly("Lapte Zuzu 3,5% 1L", "Lapte 3,", "Unt, 82%");
    }

    @Test
    void onlyTheNameIsRequired() {
        assertThat(read("nume\nLapte")).containsExactly(new Row(2, "Lapte", "", "", false));
    }

    @Test
    void whatIsWrittenIsReadBack() {
        List<Row> rows = List.of(
                new Row(2, "Lapte Zuzu 3,5% 1L", "Lapte", "12", false),
                new Row(3, "Suc \"Santal\"; 1L", "", "", false),
                new Row(4, "-20% la unt", "Unt", "0", false));

        String content = ProductFile.write(rows);

        assertThat(content).startsWith("\uFEFFnume;categorie;stoc\r\nLapte Zuzu 3,5% 1L;Lapte;12\r\n");
        assertThat(read(content)).isEqualTo(rows);
        assertThat(ProductFile.write(List.of())).isEqualTo("\uFEFFnume;categorie;stoc\r\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {"nume;categorie;stoc", "nume;stoc\r\n", "nume;stoc\n;\n\n"})
    void aFileWithOnlyTheHeaderHasNoProducts(String content) {
        assertThat(read(content)).isEmpty();
    }

    @Test
    void marksRowsWithMoreValuesThanColumns() {
        assertThat(read("nume;stoc\nLapte;1;2")).containsExactly(new Row(2, "Lapte", "", "1", true));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "\n", ";;", "Lapte;12\nPaine;3", "categorie;stoc\nLapte;1", "nume;stock\nLapte;1",
            "nume;nume\nLapte;Paine", "nume;;stoc\nLapte;;1", "nume\n\"Lapte", "nume\n\"Lapte\" Zuzu"})
    void rejectsAFileWithoutTheRightStructure(String content) {
        assertThat(errorOf(content.getBytes(StandardCharsets.UTF_8))).isEqualTo(ErrorCode.INVALID_PRODUCT_FILE);
    }

    @Test
    void rejectsAFileInAnotherEncoding() {
        assertThat(errorOf("nume\nPâine".getBytes(Charset.forName("windows-1250"))))
                .isEqualTo(ErrorCode.PRODUCT_FILE_NOT_UTF8);
    }

    @Test
    void limitsTheNumberOfProductsAndTheFileSize() {
        String rows = "\nLapte".repeat(ProductFile.MAX_ROWS);
        assertThat(read("nume" + rows)).hasSize(ProductFile.MAX_ROWS);
        assertThat(errorOf(("nume" + rows + "\nPaine").getBytes(StandardCharsets.UTF_8)))
                .isEqualTo(ErrorCode.PRODUCT_FILE_TOO_LARGE);
        assertThat(errorOf(("nume\n" + "a".repeat(ProductFile.MAX_BYTES)).getBytes(StandardCharsets.UTF_8)))
                .isEqualTo(ErrorCode.PRODUCT_FILE_TOO_LARGE);
    }

    private static List<Row> read(String content) {
        return ProductFile.read(new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)));
    }

    private static ErrorCode errorOf(byte[] content) {
        ApiException error = catchThrowableOfType(ApiException.class,
                () -> ProductFile.read(new ByteArrayInputStream(content)));
        assertThat(error).isNotNull();
        return error.getCode();
    }
}
