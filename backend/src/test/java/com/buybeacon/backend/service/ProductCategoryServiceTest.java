package com.buybeacon.backend.service;

import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.model.PlacesCategory;
import com.buybeacon.backend.model.ShopTypes;
import com.buybeacon.backend.repository.ProductCategoryVoteRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductCategoryServiceTest {

    @Mock
    private ProductCategoryStore productCategoryStore;

    @Mock
    private ProductCategoryVoteRepository votes;

    @Mock
    private TaxonomyService taxonomyService;

    @InjectMocks
    private ProductCategoryServiceImp productCategoryService;

    @Test
    void lookupCategory_shouldReturnCategory_whenKnown() {
        givenCategories(Map.of("ciocan", "ha-15"));
        when(taxonomyService.toPlacesCategory("ha-15")).thenReturn(PlacesCategory.HARDWARE_STORE);

        Optional<String> result = productCategoryService.lookupCategory("ciocan");

        assertTrue(result.isPresent());
        assertEquals("hardware_store", result.get());
    }

    @Test
    void findShopTypes_shouldUseTheStoredCategory() {
        ShopTypes hardware = new ShopTypes(true, List.of("shop=hardware"), List.of("hardware_store"), List.of());
        givenCategories(Map.of("ciocan", "ha-15"));
        when(taxonomyService.resolveShopTypes("ha-15")).thenReturn(hardware);

        assertEquals(hardware, productCategoryService.findShopTypes("ciocan"));
    }

    @Test
    void findShopTypes_shouldUseTheGenericCategory_whenProductIsUnknown() {
        ShopTypes generic = new ShopTypes(true, List.of("shop=general"), List.of("store"), List.of());
        givenCategories(Map.of());
        when(taxonomyService.resolveShopTypes("na")).thenReturn(generic);

        assertEquals(generic, productCategoryService.findShopTypes("unobtainium"));
    }

    @Test
    void findTaxonomyId_shouldReturnTheStoredIdUnchanged() {
        givenCategories(Map.of("ciocan", "ha-15"));

        assertEquals(Optional.of("ha-15"), productCategoryService.findTaxonomyId(" Ciocan "));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Lapte 1L | lapte", "lapte 1,5% | lapte", "Lapte (1 litru) | lapte", "lapte, 500 ml | lapte",
            "iPhone 15 | iphone", "Apă 6x1,5L | apa", "Apă 1 000 ml | apa",
            "Ouă 10 buc | oua", "vitamina B12 60 buc | vitamina b12", "7up 2L | 7up",
            "Vitamina B-12 60 buc | vitamina b-12", "Vitamina B 12, 60 buc | vitamina b 12", "Spray WD-40 200ml | spray wd-40",
            "iPhone-15 | iphone", "Apă 2 | apa", "Lapte 1L x 6 | lapte", "Apă x 6 | apa", "Apă x6 | apa", "6 x 1,5L apă | apa",
            "Head & Shoulders 400ml | head & shoulders", "Head & Shoulders 400ml | head shoulders",
            "Dr. Oetker budincă 50g | dr. oetker budinca", "Dr. Oetker budincă 50g | dr oetker budinca",
            "Dr. Oetker budincă | dr oetker budinca", "Cereale (miere) 500 g | cereale (miere)",
            "1 litru de lapte | lapte", "2 kg de cartofi | cartofi", "10 buc de ouă | oua", "Lapte de 1L | lapte",
            "Lapte cu 3,5% | lapte", "Semințe de in 500 g | seminte de in", "Apă 500 ml x 6 buc | apa", "Apă x 6 buc | apa",
            "Apă x6 bucăți | apa", "Baterie 9V 2 buc | baterie 9v", "Mască (3M) 5 buc | masca 3m",
            "7 Days croissant 60g | 7 days croissant", "7 Up 2L | 7 up", "1/2 kg carne | carne", "Lapte 1/2 L | lapte", "1 1/2 kg mere | mere", "Făină 650 | faina", "Săpun 3 x 90 g | sapun",
            "Bere x 6 500 ml | bere", "Bere x 6, 500 ml | bere", "Bere x 6 buc 500 ml | bere", "Bere x 500 ml | bere",
            "ulei motor 5w30 4L | ulei motor 5w30"})
    void aNameWithASizeTakesTheCategoryOfTheNameWithoutIt(String product, String saved) {
        givenCategories(Map.of(saved, "fb-1-9"));

        assertEquals(Optional.of("fb-1-9"), productCategoryService.findTaxonomyId(product));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Baterie 9V | baterie", "Bec 9 W | bec", "Baterie 5000 mAh | baterie", "Bec 4000K | bec", "Sursă 12/24V | sursa",
            "Fier 14 mg | fier", "Card 64GB | card", "Baterie 1/2 | baterie", "Cot 1/2\" | cot", "Apă x 6 V | apa",
            "Căști 3M | casti", "Mască 3M 10 buc | masca", "Cablu 5 m | cablu", "Televizor 43\" | televizor", "folie 2x3m | folie",
            "Cablu 3x1,5 | cablu", "Cablu 3 x 4 | cablu", "Cablu 3x2,5 mmp | cablu", "Cablu 2,5 mm2 | cablu", "Cameră 26 inch | camera",
            "Cameră 28x1.75 | camera", "Cartuș 35 mm | cartus", "Ulei 10-40 | ulei", "Ulei 10 40 | ulei", "Ulei 5/30 4L | ulei",
            "Ulei 5-30 4L | ulei", "Ulei 10 40 1/2 L | ulei", "Baterie 2032 | baterie", "Baterie 18650 2 buc | baterie", "Vopsea 7.1 | vopsea",
            "Vopsea 6,0 | vopsea", "Ace 21G 100 buc | ace", "Ac 21 G | ac", "Mufă x 3/4 | mufa", "Cuie x 3-5 | cuie",
            "Cuie x 40 50 | cuie", "Ramă x 10*15 | rama", "Ramă x 10 / 15 | rama",
            "Cameră 26'' | camera", "Cameră 26 '' | camera", "Cameră 26″ | camera", "Cameră 26“ | camera", "Cot 90° | cot",
            "Cuie x 40, 50 | cuie", "Cuie x 40+50 | cuie", "Cuie 40, x 50 | cuie", "Cuie 40 sau 50 | cuie", "Mufă x 3⁄4 | mufa"})
    void aSizeThatSaysWhatTheProductIsStaysInTheName(String product, String shorterName) {
        givenCategories(Map.of(shorterName, "ha-1"));

        assertEquals(Optional.empty(), productCategoryService.findTaxonomyId(product));
    }

    @Test
    void theNameWithItsOwnNumbersComesBeforeTheOneWithoutNumbers() {
        givenCategories(Map.of("iphone 15", "el-4", "iphone", "el"));

        assertEquals(Optional.of("el-4"), productCategoryService.findTaxonomyId("iPhone 15 2 buc"));
        assertEquals(Optional.of("el"), productCategoryService.findTaxonomyId("iPhone 16 2 buc"));
    }

    @Test
    void theCategoryOfTheFullNameComesFirst() {
        givenCategories(Map.of("lapte 1l", "fb-1", "lapte", "fb-1-9"));

        assertEquals(Optional.of("fb-1"), productCategoryService.findTaxonomyId("Lapte 1L"));
    }

    @Test
    void aVoteForTheFullNameComesBeforeTheOneForTheShorterName() {
        givenCategories(Map.of("lapte 1l", "fb-1"));
        when(votes.findEffectiveCategories(any(), any())).thenReturn(Map.of("lapte", "fb-1-9"));

        assertEquals(Optional.of("fb-1"), productCategoryService.findTaxonomyId("Lapte 1L"));
        assertEquals(Optional.of("fb-1-9"), productCategoryService.findTaxonomyId("Lapte 2L"));
    }

    @Test
    void votesComeBeforeTheDictionary() {
        givenCategories(Map.of("lapte", "fb-1"));
        when(votes.findEffectiveCategories(any(), any())).thenReturn(Map.of("lapte", "fb-1-9"));

        assertEquals(Optional.of("fb-1-9"), productCategoryService.findTaxonomyId("Lapte"));
    }

    @Test
    void theCategoriesOfAListAreReadTogether() {
        givenCategories(Map.of("lapte", "fb-1-9", "oua", "fb-2"));

        assertEquals(Map.of("Lapte 1L", "fb-1-9", "Ouă", "fb-2"),
                productCategoryService.findTaxonomyIds(List.of("Lapte 1L", "Ouă", "Unobtainium 2L", " ", "a\0b")));

        verify(productCategoryStore, times(1)).findCategories(
                Set.of("lapte 1l", "lapte", "oua", "unobtainium 2l", "unobtainium", "a b"));
        verify(votes, times(1)).findEffectiveCategories(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"100", "1L", "lapte", "ulei 5w30", "vitamina b12", "vitamina b-12", "vitamina b 12", "wd-40"})
    void onlyTheFullNameIsLookedUpWhenItHasNoSizeOrNothingElse(String product) {
        givenCategories(Map.of());

        assertEquals(Optional.empty(), productCategoryService.findTaxonomyId(product));
        verify(productCategoryStore).findCategories(Set.of(ProductNames.normalize(product)));
    }

    @Test
    void lookupCategory_shouldNormalize_beforeLookingUp() {
        givenCategories(Map.of("ciocan", "ha"));
        when(taxonomyService.toPlacesCategory("ha")).thenReturn(PlacesCategory.HARDWARE_STORE);

        productCategoryService.lookupCategory("  Ciocan  ");

        verify(productCategoryStore).findCategories(Set.of("ciocan"));
    }

    @Test
    void lookupCategory_shouldStripDiacritics_beforeLookingUp() {
        givenCategories(Map.of("paine", "fb"));
        when(taxonomyService.toPlacesCategory("fb")).thenReturn(PlacesCategory.SUPERMARKET);

        productCategoryService.lookupCategory("pâine");

        verify(productCategoryStore).findCategories(Set.of("paine"));
    }

    @Test
    void lookupCategory_shouldReturnEmpty_whenUnknown() {
        givenCategories(Map.of());

        Optional<String> result = productCategoryService.lookupCategory("unobtainium");

        assertTrue(result.isEmpty());
    }

    @Test
    void lookupCategory_shouldReturnEmpty_whenProductNullOrBlank() {
        assertTrue(productCategoryService.lookupCategory(null).isEmpty());
        assertTrue(productCategoryService.lookupCategory("  ").isEmpty());
        verifyNoInteractions(productCategoryStore, votes);
    }

    @Test
    void saveCategory_shouldSaveNormalizedProductWithTaxonomyId_whenCategoryValid() {
        productCategoryService.saveCategory("Ciocan", "hardware_store");

        ArgumentCaptor<String> productCaptor = ArgumentCaptor.forClass(String.class);
        verify(productCategoryStore).save(productCaptor.capture(), org.mockito.ArgumentMatchers.eq("ha"));
        assertEquals("ciocan", productCaptor.getValue());
    }

    @Test
    void saveCategory_shouldThrow_whenCategoryInvalid() {
        assertThrows(ApiException.class, () -> productCategoryService.saveCategory("ciocan", "not_a_real_category"));
        verify(productCategoryStore, never()).save(anyString(), anyString());
    }

    @Test
    void saveCategory_shouldThrow_whenProductBlank() {
        assertThrows(ApiException.class, () -> productCategoryService.saveCategory("  ", "store"));
        verify(productCategoryStore, never()).save(anyString(), anyString());
    }

    @Test
    void listCategories_shouldReturnAllFixedCategories() {
        List<PlacesCategory> categories = productCategoryService.listCategories();

        assertEquals(PlacesCategory.values().length, categories.size());
        assertTrue(categories.contains(PlacesCategory.STORE));
    }

    private void givenCategories(Map<String, String> saved) {
        when(productCategoryStore.findCategories(any())).thenAnswer(call -> {
            Map<String, String> found = new HashMap<>(saved);
            found.keySet().retainAll(call.<Collection<String>>getArgument(0));
            return found;
        });
    }
}
