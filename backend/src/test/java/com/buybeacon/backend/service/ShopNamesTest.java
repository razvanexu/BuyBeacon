package com.buybeacon.backend.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class ShopNamesTest {

    @ParameterizedTest
    @CsvSource({
            "MEGA IMAGE, Mega Image, true",
            "Mega Image Dorobanți, Mega Image, true",
            "Shop&Go Gară, Shop & Go, false",
            "Shop&Go, Shop & Go, true",
            "Bacania Janos Bacsi, Băcănia János Bácsi, true",
            "Farmacia Catena Unirii, Farmacia Catena, true",
            "Farmacia Kaufland, Kaufland, false",
            "Magazin alimentar, Magazin alimentar, false",
            "Farmacia, FARMACIA, false",
            "Dorobanți, Farmacia Dorobanți, false",
            "Mega Image, Mega Image Dorobanți, false",
            "Farmacia Catena, Farmacia Alfa, false",
            "Farmacia Catena, Farmacia, false",
            "Farmacia Unirii, Librăria Unirii, false",
            "Carrefour Market, Carrefour Express, false",
            "Totul pentru casă, Magazin pentru animale, false",
            "Magazin local Pop, Magazin local, false",
            "Magazin alimentar, Minimarket, false"})
    void aStoreIsTheShopWhoseWholeNameItHas(String store, String onMap, boolean same) {
        assertThat(ShopNames.isShopOf(store, onMap)).isEqualTo(same);
    }

    @ParameterizedTest
    @CsvSource({"Auchan, MyAuchan, true", "OBI Arad, OBI, true", "KFC, KFC Gară, true", "Shop&Go Gară, Shop & Go, true",
            "OBI Arad, Mobexpert Arad, true", "OBI, KFC, false", "Mega Image, Mega Image Dorobanți, true", "Farmacia Kaufland, Kaufland, true", "Farmacia, FARMACIA, true",
            "Magazin alimentar, Magazin alimentar, true", "Catena, Farmacia Catena, true", "MegaImage Gară, Mega Image, true", "Mega Image, Mega Sport, true",
            "Farmacia Catena, Farmacia Alfa, false", "Farmacia Catena, Farmacia, false", "Colț, Mega Image, false",
            "Farmacia Unirii, Librăria Unirii, true", "Carrefour Market, Carrefour Express, true"})
    void similarNamesShareTheirOwnWords(String first, String second, boolean similar) {
        assertThat(ShopNames.areSimilar(first, second)).isEqualTo(similar);
        assertThat(ShopNames.areSimilar(second, first)).isEqualTo(similar);
    }
}
