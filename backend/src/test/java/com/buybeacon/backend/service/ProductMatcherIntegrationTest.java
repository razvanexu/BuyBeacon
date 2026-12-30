package com.buybeacon.backend.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ProductMatcherIntegrationTest {

    @Autowired
    private ProductMatcher productMatcher;
    @Autowired
    private CategorySearchService categorySearchService;
    @Autowired
    private TaxonomyCatalog catalog;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
            "lapte | fb-1-9 | Lapte Zuzu 3,5% 1L | -",
            "lapte | fb-2-6-9 | Lapte Zuzu 3,5% 1L | fb-1-9",
            "lapte | fb-1-9 | Zuzu lapte 3,5% | fb-1-9",
            "lapte | fb | Lapte Zuzu 3,5% 1L | fb-1-9",
            "lapte | - | Lapte Zuzu 3,5% 1L | fb-1-9",
            "lapte | na | Lapte Zuzu 3,5% 1L | fb-1-9",
            "lapte | fb-1-9 | Zuzu 3,5% 1L | fb-1-9",
            "Pâine | fb-2-1-3 | Paine alba feliata Vel Pitar 500g | -",
            "oua | fb-2-12-1 | Ouă mărimea M 10 buc | -",
            "telemea | fb-2-6-2 | Telemea de vaca Napolact 350g | fb-2-6-4",
            "cafea lavazza | fb-1-3 | Cafea boabe Lavazza 1kg | fb-1-3-1",
            "hrană pentru pisici | ap-2-2-1 | Whiskas pui 1.4kg | ap-2-2-1",
            "biscuiti | fb-2-17-5 | Biscuiti Oreo 154g | -",
            "detergent | hg-10-6-11-4 | Detergent lichid Persil 2L | hg-10-9-17",
            "baterii | el-7-15-1 | Baterii AA Duracell 4 buc | -",
            "iPhone 15 | el-4-8-5 | Apple iPhone 15 128GB | el-4-8-5",
            "iphone 15 | - | iPhone 15 Pro | -",
            "apa 1,5 l | fb-1-16 | Apa plata Borsec 1.5L | -",
            "lapte 3.5% | fb-1-9 | Lapte Zuzu 3,5 % 1 L | -",
            "lapte 1 % | fb-1-9 | Lapte degresat 1% 1 litru | -",
            "lapte 1 litru | fb-1-9 | Lapte Zuzu 3,5% 1L | -",
            "faina 1 kilogram | fb-2-5-20 | Faina alba 000 Baneasa 1kg | -",
            "Lapte 1\u00a0% | fb-1-9 | Lapte 1% 1L | -",
            "Lapte 1\u00a0litru | fb-1-9 | Lapte 1% 1L | -",
            "Lapte 1,0 L | fb-1-9 | Lapte 1L | -",
            "lapte 0,5 l | fb-1-9 | Lapte Zuzu 500 ml | -",
            "zahar 1 kg | fb-2-5-30 | Zahar Margaritar 1.000 g | -",
            "apa 1,5 l | fb-1-16 | Apa plata Borsec 6x1,5L | -",
            "bere fara alcool | fb-1-8-1 | Bere Heineken 0.0% fără alcool 0,5L | -",
            "bere fara alcool | fb-1-8-1 | Bere Heineken alcohol free | fb-1-8-1",
            "suc fara zahar | fb-1-7 | Suc de portocale fara adaos de zahar | fb-1-7",
            "suc portocale | fb-1-7 | Suc fara zahar de portocale | fb-1-7",
            "bere cu alcool | fb-1-1-1 | Bere Ursus cu 5% alcool | fb-1-1-1",
            "oua 10 | fb-2-12-1 | Oua marimea M 10buc | -",
            "folie 2x3m | - | Folie 2 m x 3 m | -",
            "apa 0,5L | fb-1-16 | Apa 1/2 L | fb-1-16",
            "ceapa | fb-2-10-8-35 | Cepe galbene 1kg | -",
            "merele | fb-2-10-7-1 | Mere rosii 1kg | -",
            "lapte 1L | fb-1-9 | Lapte Zuzu 1Lx6 | -",
            "baterii AAA 4 | el-7-15-1 | Baterii AAA x4 | -",
            "apa 6x1,5 | fb-1-16 | Apa 1,5L x 6 | -",
            "ceapa | fb-2-10-8-35 | Cepe galbene 1kg | fb-2-10-8-35",
            "ulei 10w40 | vp-1-5-5-8 | Ulei Castrol 10W-40 4L | vp-1-5-5-8",
            "bere fara alcool | fb-1-8-1 | Bere Heineken 0.0 0,5L | fb-1-1-1",
            "televizor 55 inch | - | Televizor Samsung 55\" | -",
            "apa 1,5L x 6 | fb-1-16 | Apa plata Borsec 6x1,5L | -",
            "crema spf50 | - | Crema SPF 50 | -",
            "saltea 160/200 | - | Saltea 160 x 200 cm | -",
            "suc fara zahar adaugat | fb-1-7 | Suc fara adaos de zahar | fb-1-7",
            "paine cu lapte | fb-2-1-3 | Paine fara gluten, contine lapte | fb-2-1-3",
            "folie 30 cm | - | Folie 30 cm x 10 m | -",
            "folie 10m | - | Folie 30cm x 10m | -",
            "saltea 160x200 | - | Saltea 160x200x20cm | -",
            "ou | fb-2-12-1 | Oua 10 buc | -",
            "ou | - | Oua 10 buc | -",
            "lapte fara lactoza | fb-1-9 | Lapte lactose free 1L | -",
            "bere 0% alcool | fb-1-8-1 | Bere fără alcool Ursus | -",
            "cola zero zahar | fb-1-7 | Cola fara zahar 2L | fb-1-7",
            "Cereale fără gluten, lapte și ouă | fb-2-11 | Cereale fără gluten, lapte și ouă | -",
            "cablu 3x1,5 | - | Cablu electric 3x1,5 mmp | -",
            "apa 6x1,5 | fb-1-16 | Apa plata 6x1,5L | -",
            "telefon 16GB | el-4-8-5 | Telefon 4/16GB | el-4-8-5",
            "cearceaf 160x200 | - | Cearceaf 160x200 cm | -",
            "cearceaf 160 x 200 cm | - | Cearceaf 200x160 | -",
            "folie 2x3m | - | Folie 200 x 300 cm | -",
            "iphone 15 | - | iPhone 15 - 128GB | -",
            "incarcator 24V | - | Incarcator auto 12/24V | -",
            "casti fara fir | - | Casti fara fire Sony | -",
            "unt 200g | fb-2-6-1 | Unt 82% -200g | fb-2-6-1",
            "lapte zuzu | - | 500ml Lapte Zuzu | -",
            "cablu 1,5 mmp | - | Cablu 1,5mm² | -",
            "becuri | hg-13-7 | Bec LED E27 | -",
            "7 up | - | 7 Up 2L | -",
            "calculator dell | - | Calculator unitate centrala Dell 8GB | -",
            "lapte de migdale | fb-1-10 | Lapte Alpro de migdale 1L | -",
            "baterie bucatarie | - | Baterie bucatarie Grohe | -",
            "bere 1 l | fb-1-1-1 | Bere Ursus 1 000 ml | -",
            "sos 500 ml | - | Sos 500,000 ml | -",
            "vitamina c 1000 mg | - | Vitamina C 1,000 mg | -",
            "sos 6x500 | - | Sos 6 x 500,000 ml | -",
            "apa 6x1,500 | fb-1-16 | Apa 6 x 1,500 L | -",
            "apa 6x1,5 | fb-1-16 | Apa 6 x 1,500 L | -",
            "apa 6x1,5 | fb-1-16 | Apa 06 x 1,5 L | -",
            "folie 1,500 x 2,000 | - | Folie 1,500 x 2,000 m | -",
            "folie 1,5 x 2 | - | Folie 1,500 x 2,000 m | -",
            "burghiu 06x100 | - | Burghiu 06 x 100 mm | -",
            "burghiu 6x100 | - | Burghiu 06 x 100 mm | -",
            "burghiu 06x100 mm | - | Burghiu 6x100 | -",
            "Cabluri seriale și RS‑232 | el-7-7-5-5 | StarTech ICUSB232 | el-7-7-5-5",
            "lapte | fb-1-9 | 500 ml Lapte Zuzu | -",
            "lapte | - | 500 ml Lapte Zuzu | -",
            "2 kg mere | - | Mere 2 kg | -",
            "oua | fb-2-12-1 | 10 buc oua | -",
            "apa x 6 | fb-1-16 | Apa plata 1,5L x 6 | -",
            "6 x lapte | fb-1-9 | Lapte Zuzu 6 x 1L | -",
            "lapte | fb-1-9 | Zuzu 1L, poate contine urme de lapte | fb-1-9",
            "cartela orange | - | Cartele Orange Prepay 10 euro | -",
            "sare pentru masina de spalat | - | Sare pentru masina de spalat vase Finish 1,5kg | -",
            "sampon | hb-3-10-13-3 | Sampon par gras 400ml | -",
            "vitamina a | - | Vitamina A 10000 UI 30 capsule | -",
            "vitamina a | - | Vitamina A forte | -",
            "vitamina a | - | Vitaminele A, C si E | -",
            "seminte de in | - | Seminte de in 500g | -",
            "seminte de in | - | Seminte de in bio macinate | -",
            "hartie a4 | - | Hartie A 4 500 coli | -",
            "lapte cu 3,5% grasime | fb-1-9 | Lapte 3,5% grasime 1L | -",
            "Comutatoare de nivel 2 | el-12-3-2 | Cisco Catalyst | el-12-3-2"})
    void findsTheWantedProduct(String wanted, String wantedCategory, String sold, String soldCategory) {
        assertThat(matches(wanted, wantedCategory, sold, soldCategory)).isTrue();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
            "lapte | fb-1-9 | Ciocolata cu lapte Milka 100g | -",
            "lapte | fb | Ciocolata cu lapte Milka 100g | fb-2-3-2",
            "lapte | - | Ciocolata cu lapte Milka 100g | fb-2-3-2",
            "lapte | fb-1-9 | Lapte de corp Nivea 400ml | hb-3-2-9",
            "lapte | fb-1-9 | Lapte de corp Nivea 400ml | -",
            "lapte | fb-1-9 | Lapte demachiant Nivea 200ml | -",
            "apa | fb-1-16 | Apa oxigenata 3% 200ml | -",
            "apa | fb-1-16 | Apa micelara Garnier 400ml | -",
            "apa | fb-1-16 | Apa de toaleta Hugo Boss 50ml | -",
            "apa | fb-1-16 | Apa de gura Listerine 500ml | -",
            "lapte zuzu | fb-1-9 | Lapte Napolact 1,5% 1L | fb-1-9",
            "telemea | fb-2-6-2 | Mozzarella Galbani 125g | fb-2-6-2",
            "hrana pisici | ap-2-2-1 | Hrana uscata caini Pedigree 3kg | ap-2-3-3",
            "apa | fb-1-16 | Apa de gura Listerine 500ml | hb-3-12",
            "iPhone 15 | - | iPhone 16 128GB | -",
            "samsung galaxy s21 | - | Samsung Galaxy S21e | -",
            "lapte 1,5% | fb-1-9 | Lapte Zuzu 3,5% 1L | -",
            "lapte 1,5% | fb-1-9 | Lapte Zuzu 1% 5 x 1L | -",
            "Lapte 1% | fb-1-9 | Lapte 3,5% 1 litru | -",
            "Lapte 1 % | fb-1-9 | Lapte 3,5 % 1 litru | -",
            "lapte 1 litru | fb-1-9 | Lapte 1 bucata 5 litri | -",
            "Bere cu alcool | fb-1-1-1 | Bere Heineken fără alcool | fb-1-1-1",
            "bere alcool | fb-1-1-1 | Bere non-alcool Heineken | fb-1-1-1",
            "bere cu alcool | fb-1-1-1 | Bere Heineken 0% alcool | fb-1-1-1",
            "bere fara alcool | fb-1-8-1 | Bere Ursus 5% alcool | fb-1-1-1",
            "paine cu gluten | fb-2-1-3 | Paine gluten free 300g | fb-2-1-3",
            "suc cu zahar | fb-1-7 | Suc fara adaos de zahar | fb-1-7",
            "biscuiti cu lactoza | fb-2-17-5 | Biscuiti fara zahar si lactoza | fb-2-17-5",
            "lapte 1 l | fb-1-9 | Lapte 10 l | -",
            "zahar 1 g | fb-2-5-30 | Zahar 1.000 g | -",
            "Bere cu alcool | fb-1-1-1 | Bere Heineken alcool 0,0% | fb-1-1-1",
            "Cereale cu lapte | fb-2-11 | Cereale fără gluten, lapte și ouă | fb-2-11",
            "termometru +10°C | - | Termometru -10°C | -",
            "sursa +12 V | - | Sursa -12 V | -",
            "biscuiti cu lapte | fb-2-1 | Biscuiti poate contine urme de lapte | fb-2-1",
            "cablu .5 m | - | Cablu 5m | -",
            "folie 2x3m | - | Folie 2 bucăți 3m | -",
            "portocale | fb-2-10-7-10-6 | Suc de portocale 1L | -",
            "ulei de masline | fb-2-5-12 | Ton in ulei de masline Rio Mare 160g | -",
            "mozzarella | fb-2-6-2 | Pizza mozzarella Dr. Oetker 335g | -",
            "cascaval | fb-2-6-2 | Covrigi cu cascaval 80g | -",
            "lapte de migdale | fb-1-10 | Sampon cu lapte de migdale 400ml | -",
            "guma de mestecat | fb-2-3-6 | Guma de sters | -",
            "baterii | el-7-15-1 | Baterie sanitara chiuveta | -",
            "bere fara alcool | fb-1-8-1 | Bere Ursus 1 000 ml | -",
            "sos 500 l | - | Sos 500,000 ml | -",
            "vitamina c 1 mg | - | Vitamina C 1,000 mg | -",
            "carte | me-1 | Cartele Orange Prepay 10 euro | -",
            "sare | fb-2-16-4 | Sare pentru masina de spalat vase Finish 1,5kg | -",
            "sare | fb-2-16-4 | Sare de piscina 25kg | -",
            "apa | fb-1-16 | Apa de parbriz iarna 4L | -",
            "unt | fb-2-6-1 | Unt de cacao pentru buze | -",
            "lapte | fb-1-9 | Lapte de plaja SPF 50 | -",
            "lapte | fb-1-9 | Lapte de curatare fata | -",
            "lapte | fb-1-9 | Lapte autobronzant | -",
            "pui | fb-2-12-2-2-5-1 | Pui de plus jucarie | -",
            "sampon | hb-3-10-13-3 | Sampon pentru caini | -",
            "sampon | hb-3-10-13-3 | Sampon covoare Vanish | -",
            "sampon | hb-3-10-13-3 | Sampon cu aloe vera si extract de ovaz Vitapol pentru caini | -",
            "iphone x | - | iPhone 15 64GB | -",
            "baterii | el-7-15-1 | Baterie auto 12V 60Ah | -",
            "baterii | el-7-15-1 | Baterie bucatarie Grohe | -",
            "baterii | el-7-15-1 | Baterie baie cromata | -",
            "baterii | el-7-15-1 | Baterie dus termostatata | -",
            "baterii | el-7-15-1 | Baterie cada Ferro | -",
            "lapte de migdale | fb-1-10 | Lapte de corp cu migdale 400ml | -",
            "lapte de migdale | fb-1-10 | Lapte demachiant cu migdale 200ml | -",
            "biscuiti | fb-2-17-5 | Biscuiti pentru caini | -",
            "sare | fb-2-16-4 | Sare de baie lavanda | -",
            "lapte | fb-1-9 | Lapte pisici Whiskas | -",
            "cola | fb-1-7 | Coli A4 500 buc | -",
            "suc de măr | fb-1-7 | Suc din portocale mari 1L | fb-1-7",
            "robinet 1/2 inch | - | Robinet 1 1/2 inch | -",
            "cola | fb-1-7 | Coala A4 | -",
            "termometru 10C | - | Termometru -10C | -",
            "paste | fb-2-14 | Pastile de frana Bosch | -",
            "paste | fb-2-14 | Pasta de tomate Sultan 70g | -",
            "aptamil 1 | bt-10 | Aptamil 1+ 800g | bt-10",
            "biscuiti cu lapte | fb-2-1 | Biscuiti 0% lapte | fb-2-1",
            "termometru 10-50°C | - | Termometru -10-50°C | -",
            "pui | fb-2-12-2-2-5-1 | Whiskas pui 1.4kg | -",
            "galaxy s21+ | - | Galaxy S21 128GB | -",
            "cearceaf 160x200 | - | Cearceaf 140x200 cm | -",
            "cablu 5mmp | - | Cablu 1,5mmp | -",
            "apa 2L | fb-1-16 | Apa 1/2 L | fb-1-16",
            "mere 2 kg | fb-2-10-7-1 | Mere 1-2 kg | fb-2-10-7-1",
            "suc de măr | fb-1-7 | Suc mare portocale 2L | fb-1-7",
            "cană | - | Canal cablu 20mm | -",
            "fara | fb-2-1-3 | Paine alba | fb-2-1-3",
            "lapte | fb-1-9 | Nivea lapte de corp 400ml | -",
            "biscuiti cu lapte | fb-2-1 | Biscuiti poate sa contina lapte | fb-2-1",
            "suc cu zahar | fb-1-7 | Suc 0% de zahar | fb-1-7",
            "lapte 15 | fb-1-9 | Zuzu 1L | fb-1-9",
            "Comutatoare de nivel 3 | el-12-3-2 | Cisco Catalyst | el-12-3-2",
            "lapte | fb-1-9 | 100% | fb-1-9",
            "vitamina a | - | Vitamina C 1000mg | -",
            "vitamina a | - | Vitamina C a la carte | -",
            "seminte de in | - | Seminte de dovleac 500g | -",
            "ulei de in | - | Ulei de masline 1L | -",
            "folie pe | - | Folie aluminiu 10m | -",
            "cablu cu 3x1,5 | - | Cablu Al 3x1,5 | -",
            "100 | fb-1-9 | Lapte Zuzu 100 | fb-1-9"})
    void skipsOtherProducts(String wanted, String wantedCategory, String sold, String soldCategory) {
        assertThat(matches(wanted, wantedCategory, sold, soldCategory)).isFalse();
    }

    @Test
    void everyCategoryIsFoundByItsNameTypedOnAKeyboard() {
        assertThat(jdbcTemplate.queryForList("SELECT name_ro FROM taxonomy_categories", String.class))
                .allSatisfy(name -> assertThat(catalog.findByName(name.replaceAll("\\p{Pd}", "-").replaceAll("[„”]", "\"")))
                        .as(name).isNotEmpty());
    }

    @Test
    void everyCategoryIsRecognisedByItsOwnName() {
        List<String> missed = jdbcTemplate.query("SELECT id, name_ro FROM taxonomy_categories WHERE id <> 'na'",
                (row, number) -> productMatcher.wantedProduct(row.getString("name_ro"), row.getString("id"))
                        .namedLikeItsCategory() ? null : row.getString("id") + " " + row.getString("name_ro")).stream()
                .filter(Objects::nonNull)
                .toList();

        assertThat(missed).isEmpty();
    }

    private boolean matches(String wanted, String wantedCategory, String sold, String soldCategory) {
        String category = soldCategory == null
                ? categorySearchService.findBestCategories(List.of(sold)).get(sold)
                : soldCategory;
        return productMatcher.matches(productMatcher.wantedProduct(wanted, wantedCategory),
                productMatcher.soldProduct(sold, category, soldCategory != null));
    }
}
