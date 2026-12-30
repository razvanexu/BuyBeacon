package com.buybeacon.backend.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class ProductTermTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Lapte 1% | lapte 1%",
            "Lapte 1,50 % | lapte 1.5%",
            "Lapte 1\u00a0% 1\u00a0litru | lapte 1% 1000ml",
            "Lapte 3.5%grăsime | lapte 3.5% grasime",
            "Reduceri % azi | reduceri azi",
            "Apă 1,0 L | apa 1000ml",
            "Apă 1L | apa 1000ml",
            "Apă 0,5 litri | apa 500ml",
            "Apă 50 cl. | apa 500ml",
            "Apă 1.000 ml | apa 1000ml",
            "Apă 6x1,5L | apa 6 1500ml ~1.5x6",
            "Apă 6 × 1,5 L | apa 6 1500ml ~1.5x6",
            "Apă 6 x 1,5 L | apa 6 1500ml ~1.5x6",
            "iPhone X 64GB | iphone x 64gb",
            "Lichid parbriz 20 de litri | lichid parbriz 20000ml",
            "Zahăr 1.000 g | zahar 1000000mg",
            "Pâine 1.500 kg | paine 1500000mg",
            "Unt 200gr. | unt 200000mg",
            "Paracetamol 500mg | paracetamol 500mg",
            "Cablu 1,5 metri | cablu 1500mm",
            "Șervețele 1.000 buc | servetele 1000",
            "Ouă 10bucăți | oua 10",
            "Făină 000 | faina 000",
            "iPhone 15 | iphone 15",
            "Tastatură K380 | tastatura k380",
            "Bec E27, 9 W | bec e27 9w",
            "Bec E27 l | bec e27 l",
            "Aparat foto 360 de grade | aparat foto 360 grade",
            "Versiunea 10.4.2 | versiunea 10.4.2",
            "Sos 500,000 ml | sos 500ml",
            "Bere 33,000 cl | bere 330ml",
            "Blat 60,250 cm | blat 602.5mm",
            "Cablu 1.000 cm | cablu 10000mm",
            "Zahăr 1,000.5 g | zahar 1000500mg",
            "Apă 1,000,000 L | apa 1000000000ml",
            "Vitamina C 1,000 mg | vitamina c 1000mg",
            "Colagen 10,000 mg | colagen 10000mg",
            "Unt 1,500 g | unt 1500000mg",
            "Apă 1,000,000 ml | apa 1000000ml",
            "Sos 6 x 500,000 ml | sos 6 500ml ~500x6 ~500000x6",
            "Apă 6 x 1,500 L | apa 6 1500ml ~1.5x6 ~1500x6",
            "Apă 1,500 L x 6 | apa 1500ml 6 ~x6 ~1.5x6 ~1500x6",
            "Apă 06 x 1,5 L | apa 06 1500ml ~1.5x6",
            "Placă 500,000 x 250,000 mm | placa 250mmx500mm=250x500=250000x500000 ~500mm ~250mm",
            "Placă 10,000 x 5,000 mm | placa 10000mmx5000mm=10000x5000 ~10000mm ~5000mm",
            "Folie 1,500 x 2,000 m | folie 1500mmx2000mm=1.5x2=1500x2000 ~1500mm ~2000mm",
            "Placă 1000 mm x 600 | placa 1000mmx600=1000x600 ~1000mm ~600",
            "Burghiu 06 x 100 mm | burghiu 100mmx6mm=100x6 ~6mm ~100mm",
            "Sos 500.000 ml | sos 500000ml",
            "Făină 1,000 kg | faina 1000000mg",
            "Zahăr 250,500 g | zahar 250500mg",
            "Zahăr 1.000,5 g | zahar 1000500mg",
            "Ciment 1.000,5 kg | ciment 1000500000mg",
            "Cablu 1.500,00 mm | cablu 1500mm",
            "Baterie externă 10,000 mAh | baterie externa 10000mah",
            "Bec 3,000 K | bec 3000k",
            "Televizor 43\" | televizor 43"})
    void quantitiesAreComparedByValue(String name, String terms) {
        assertThat(parse(name)).isEqualTo(terms);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Bere cu alcool | bere alcool",
            "Bere fără alcool | bere !alcool",
            "Bere non-alcool | bere !alcool",
            "Bere 0,0% alcool | bere ~0% !alcool",
            "Bere alcohol free | bere !alcool",
            "Pâine gluten free 300g | paine !gluten 300000mg",
            "Cola zero zahăr | cola ~zero !zahar",
            "Cola Zero 2L | cola zero 2000ml",
            "Cola zero | cola zero",
            "Suc fără zahăr de mere | suc !zahar mere",
            "Suc fără adaos de zahăr | suc ~adaos !zahar",
            "Biscuiți fără zahăr și lactoză cu ovăz | biscuiti !zahar !lactoza ovaz",
            "Biscuiți fără zahăr, cu ovăz și miere | biscuiti !zahar ovaz miere",
            "Pantofi Nike Free | pantofi nike free",
            "Bere fără | bere"})
    void excludedIngredientsAreKeptApart(String name, String terms) {
        assertThat(parse(name)).isEqualTo(terms);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "%", ".", "...", "1.", ",5", "x", "6x", "0", "fara", "free", "de l", "1 de", "99999999999999999999,9 kg", "1/0 L", "1/", "/2", "5-", "-", "1-", "1 1/2", "1/2/3", ")", "0 de", "de 0", "poate", "0%)"})
    void unusualTextIsAccepted(String name) {
        assertThatCode(() -> ProductTerm.parse(name)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Bere Heineken alcool 0,0% | bere heineken !alcool ~0%",
            "Bere 0,0% vol. alcool | bere ~0% !alcool",
            "Iaurt zahăr 0 g | iaurt !zahar ~0mg",
            "Bere alcool 0% zahăr 5g | bere !alcool ~0% zahar 5000mg",
            "Lapte 0% grăsime | lapte ~0% !grasime",
            "Suc 0 adaos de zahăr | suc ~0 ~adaos !zahar",
            "Cereale fără gluten, lapte și ouă | cereale !gluten ?lapte ?oua",
            "Cereale fără gluten, porumb și secară, 500g | cereale !gluten ?porumb ?secara 500000mg",
            "Cereale fără gluten/lactoză | cereale !gluten !lactoza",
            "Ciocolată fără zahăr, lapte | ciocolata !zahar ?lapte",
            "Ciocolată fără zahăr cu lapte | ciocolata !zahar lapte",
            "Lapte fără lactoză, Zuzu, 1L | lapte !lactoza zuzu 1000ml",
            "Suc nu conține zahăr | suc !zahar",
            "Biscuiți poate conține urme de lapte | biscuiti ?poate ?contine ?urme ?lapte",
            "Biscuiți, urme de nuci, 100g | biscuiti ?urme ?nuci 100000mg",
            "Biscuiți fără urme de lapte | biscuiti ~urme !lapte",
            "Pâine gluten & lactose free | paine !gluten !lactoza"})
    void doubtfulIngredientsMatchNothing(String name, String terms) {
        assertThat(parse(name)).isEqualTo(terms);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Termometru -10°C | termometru -10c", "Termometru +10°C | termometru 10c", "Termometru -10C | termometru -10c",
            "Termometru −10 grade | termometru -10 grade", "Baterii AA - 4 buc | baterii aa 4 ~aa4",
            "Baterii AA -4 buc | baterii aa 4 ~aa4", "Unt 82% -200g | unt 82% 200000mg",
            "Sursă -12 V | sursa -12v", "Sursă +12 V | sursa 12v", "Bere -0% alcool | bere ~0% !alcool",
            "Placă 1000 mm x 600 mm | placa 1000mmx600mm=1000x600 ~1000mm ~600mm", "Placă 1000mmx600mm | placa 1000mmx600mm=1000x600 ~1000mm ~600mm",
            "Placă 1 m x 60 cm | placa 1000mmx600mm ~1000mm ~600mm", "Placă 100 x 60 cm | placa 1000mmx600mm=100x60 ~1000mm ~600mm", "Interval 5-10 | interval 5-10",
            "Cablu .5 m | cablu 500mm", "Cablu ,5 m | cablu 500mm", "Cablu nr.5 | cablu nr 5 ~nr5", "Cablu ... 5m | cablu 5000mm",
            "Folie 2x3m | folie 2000mmx3000mm=2x3 ~2000mm ~3000mm",
            "Folie 2 m x 3 m | folie 2000mmx3000mm=2x3 ~2000mm ~3000mm",
            "Folie 3m x 200 cm | folie 2000mmx3000mm ~3000mm ~2000mm", "Folie 2 bucăți 3m | folie 2 3000mm",
            "Cutie 10 x 20 x 30 cm | cutie 100mmx200mmx300mm=10x20x30 ~100mm ~200mm ~300mm "
                    + "~200mmx300mm=20x30 ~100mmx300mm=10x30 ~100mmx200mm=10x20", "Cearceaf 160x200 | cearceaf 160x200 ~160 ~200",
            "Apă 6x1,5L | apa 6 1500ml ~1.5x6", "Apă 6 x 1,5 L | apa 6 1500ml ~1.5x6", "Ciocolată 4 x 100 g | ciocolata 4 100000mg ~100x4"})
    void signsDecimalsAndDimensionsKeepTheirMeaning(String name, String terms) {
        assertThat(parse(name)).isEqualTo(terms);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Cablu 1,5mmp | cablu 1.5mmp", "Cablu 2,5 mmp | cablu 2.5mmp", "Cablu 2,5mm² | cablu 2.5mmp",
            "Cablu 3x1,5mmp | cablu 3 1.5mmp ~1.5x3", "Cablu 3 x 1,5 mm2 | cablu 3 1.5mmp ~1.5x3",
            "Baterie 1,5kWh | baterie 1500wh", "Router 2,4GHz | router 2400000000hz",
            "Baterie auto 60Ah | baterie auto 60000mah", "Bec 3000 K | bec 3000k", "Piesă 1,5xyz | piesa 1.5xyz",
            "Apă 1/2 L | apa 500ml", "Apă 1 1/2 L | apa 1500ml", "Suport 24/7 | suport 24/7", "Țeavă 1/2 | teava 1/2",
            "Mere 1-2 kg | mere 1000000-2000000mg", "Mere 1 - 2 kg | mere 1 2000000mg", "iPhone 15 - 128GB | iphone 15 128gb",
            "Încărcător 12/24V | incarcator 12v 24v", "Încărcător 5 12/24V | incarcator 5 12v 24v",
            "Galaxy S21+ | galaxy s21+", "Robinet 1/2\" | robinet 1/2", "Robinet 1 1/2 inch | robinet 1 1/2",
            "Lapte 1Lx6 | lapte 1000ml 6 ~1x6", "Ciocolată 100gx4 | ciocolata 100000mg 4 ~100x4",
            "Baterii AAA x4 | baterii aaa x4 ~4", "Biscuiți fără proteine din lapte | biscuiti !proteine ?lapte",
            "Suc fără zahăr din mere | suc !zahar mere",
            "Biscuiți fabricați în unitate care folosește lapte | biscuiti fabricati ?unitate ?care ?foloseste ?lapte", "Ulei 10W-40 4L | ulei 10w40 4000ml", "Ulei 10W40 | ulei 10w40",
            "Televizor 55 inch | televizor 55", "Televizor 55\" | televizor 55", "Apă 1,5L x 6 | apa 1500ml 6 ~1.5x6",
            "Cremă SPF 50 | crema spf 50 ~spf50", "Saltea 160/200 | saltea 160x200", "Pampers 4+ | pampers 4+", "Ofertă 3+1 | oferta 3 1",
            "Telefon 4/16GB | telefon 4gb 16gb", "Termometru -10-50°C | termometru -10-50c",
            "Lentile -1/2 | lentile -1/2", "Vitamina C+zinc | vitamina c zinc", "Cablu + adaptor | cablu adaptor",
            "Lapte 1,5-3,5% | lapte 1.5-3.5%", "Scutece 12-24 luni | scutece 12-24 luni",
            "Lapte 1L - 6 buc | lapte 1000ml 6", "Folie 2x.5m | folie 2000mmx500mm=0.5x2 ~2000mm ~500mm"})
    void fractionsRangesAndOtherUnitsStayWhole(String name, String terms) {
        assertThat(parse(name)).isEqualTo(terms);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Suc 0% de zahăr | suc ~0% !zahar", "Suc 0g de zahăr | suc ~0mg !zahar",
            "Cafea 0,0 mg de cofeină | cafea ~0mg !cofeina", "Bere (alcool max. 0%) | bere !alcool max ~0%",
            "Iaurt 0% zahăr 0% grăsime | iaurt ~0% !zahar !grasime",
            "Biscuiți poate să conțină lapte | biscuiti ?poate ?sa ?contina ?lapte",
            "Biscuiți pot avea urme lapte | biscuiti ?pot ?avea ?urme ?lapte",
            "Biscuiți (poate conține nuci) cu ciocolată | biscuiti ?poate ?contine ?nuci ciocolata",
            "Biscuiți (poate conține nuci) ciocolată | biscuiti ?poate ?contine ?nuci ciocolata",
            "Biscuiți pot conține lapte 2% și ouă | biscuiti ?pot ?contine ?lapte 2% ?oua",
            "Lapte lactose free 1L | lapte !lactoza 1000ml", "Unt de arahide sugar free | unt arahide !zahar",
            "Pâine gluten, lactose free | paine ?gluten !lactoza", "Sugar free gum | !zahar gum",
            "Suc zahăr 0% sare 0% | suc !zahar ~0% !sare", "Bere 0% alcool 0,5L | bere ~0% !alcool 500ml",
            "Iaurt fără zahăr, grăsime 2% | iaurt !zahar grasime 2%",
            "Biscuiți ar putea conține lapte | biscuiti ar ?putea ?contine ?lapte",
            "Bere Heineken 0.0 0,5L | bere heineken ~0 500ml !alcool", "Bere 0% zahăr | bere ~0% !zahar",
            "Pâine fără gluten, conține lapte | paine !gluten contine lapte",
            "Suc fără zahăr adăugat | suc !zahar ~adaugat",
            "Biscuiți 0% lapte | biscuiti ~0% !lapte", "Biscuiți, lapte: 0% | biscuiti ?lapte 0%",
            "Iaurt din lapte 0% grăsime | iaurt lapte ~0% !grasime", "Pâine lapte free | paine !lapte",
            "Cereale (fără gluten), lapte | cereale !gluten lapte"})
    void labelsAreReadToTheirEnd(String name, String terms) {
        assertThat(parse(name)).isEqualTo(terms);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Vitamina A | vitamina a", "Vitamina A 10000 UI | vitamina a 10000 ui ~a10000",
            "Vitamina A forte | vitamina a forte", "Vitaminele A, C și E | vitaminele a c e",
            "Vitamina A+E | vitamina a e", "Semințe de in | seminte in", "Semințe de in 500g | seminte in 500000mg",
            "Ulei de in presat la rece | ulei in presat rece", "In boabe | in boabe",
            "Pâine cu in și susan | paine in susan", "Folie PE 4 m | folie pe 4000mm",
            "Folie Al, 10 m | folie al 10000mm", "Cablu Cu 3x1,5 | cablu cu 1.5x3 ~3 ~1.5",
            "Țeavă Cu 15 mm | teava cu 15mm", "Lapte cu 3,5% grăsime | lapte 3.5% grasime",
            "Ton în ulei | ton ulei", "Folie pe rolă | folie rola", "Salată a casei | salata casei",
            "Pâine fără gluten cu in, lapte | paine !gluten in lapte",
            "Apă x 6 | apa ~x 6 ~x6", "6 x lapte | 6 ~x lapte", "iPhone X 64GB | iphone x 64gb",
            "Bere Ursus 1 000 ml | bere ursus 1000ml", "Baterie 10 000 mAh | baterie 10000mah",
            "Bere 0 ml | bere 0ml", "Făină 000 1 kg | faina 000 1000000mg", "iPhone 15 128 GB | iphone 15 128gb",
            "Calculator unitate centrală Dell 8GB | calculator unitate centrala dell 8gb",
            "Biscuiți produși într-o unitate ce folosește nuci | biscuiti produsi intr o ?unitate ?ce ?foloseste ?nuci"})
    void aLinkWordThatNamesAThingIsKept(String name, String terms) {
        assertThat(parse(name)).isEqualTo(terms);
    }

    @Test
    void aVeryLongNameIsReadQuickly() {
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> ProductTerm.parse("fara a" + ",".repeat(100_000)));
    }

    static List<String> storeNames() throws IOException {
        return new ClassPathResource("category_search_store_products.csv").getContentAsString(StandardCharsets.UTF_8)
                .lines().skip(1).map(line -> line.split(";")[0]).toList();
    }

    @ParameterizedTest
    @MethodSource("storeNames")
    void theWayANameIsWrittenDoesNotChangeItsTerms(String name) {
        for (String written : List.of(
                name.toUpperCase(Locale.ROOT),
                name.replace(" ", "\u00a0"),
                "  " + name.replace(" ", "   ") + " ",
                name.replaceAll("(?<=\\d),(?=\\d)", "."),
                name.replaceAll("(?<=\\d)[.](?=\\d)", ","),
                name.replaceAll("(?<=[ ,.]\\d{1,4})(?=(?:ml|l|L|g|kg|m|W|mg|buc|%)(?: |$))", " "),
                name.replaceAll("(?<=[ ,.]\\d{1,4}) ?L(?= |$)", " litri"),
                name.replaceAll("(?<=[ ,.]\\d{1,4})g(?= |$)", " de grame"))) {
            assertThat(parse(written)).as(written).isEqualTo(parse(name));
        }
    }

    @ParameterizedTest
    @MethodSource("storeNames")
    void anotherNumberIsAnotherProduct(String name) {
        for (int i = 0; i < name.length(); i++) {
            if (Character.isDigit(name.charAt(i))) {
                char other = name.charAt(i) == '9' ? '8' : '9';
                List<ProductTerm> changed = ProductTerm.parse(name.substring(0, i) + other + name.substring(i + 1));
                List<ProductTerm> original = ProductTerm.parse(name);
                assertThat(changed).as("digit %d of %s", i, name)
                        .anyMatch(term -> original.stream().noneMatch(term::isSameAs));
            }
        }
    }

    private static String parse(String name) {
        return ProductTerm.parse(name).stream()
                .map(term -> switch (term.presence()) {
                    case PRESENT -> term.text();
                    case IMPLIED -> "~" + term.text();
                    case ABSENT -> "!" + term.text();
                    case UNCLEAR -> "?" + term.text();
                })
                .collect(Collectors.joining(" "));
    }
}
