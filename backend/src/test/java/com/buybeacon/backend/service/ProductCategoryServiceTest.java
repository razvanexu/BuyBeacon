package com.buybeacon.backend.service;

import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.model.PlacesCategory;
import com.buybeacon.backend.model.ShopTypes;
import com.buybeacon.backend.repository.ProductCategoryVoteRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
        when(productCategoryStore.findCategory("ciocan")).thenReturn(Optional.of("ha-15"));
        when(taxonomyService.toPlacesCategory("ha-15")).thenReturn(PlacesCategory.HARDWARE_STORE);

        Optional<String> result = productCategoryService.lookupCategory("ciocan");

        assertTrue(result.isPresent());
        assertEquals("hardware_store", result.get());
    }

    @Test
    void findShopTypes_shouldUseTheStoredCategory() {
        ShopTypes hardware = new ShopTypes(true, List.of("shop=hardware"), List.of("hardware_store"), List.of());
        when(productCategoryStore.findCategory("ciocan")).thenReturn(Optional.of("ha-15"));
        when(taxonomyService.resolveShopTypes("ha-15")).thenReturn(hardware);

        assertEquals(hardware, productCategoryService.findShopTypes("ciocan"));
    }

    @Test
    void findShopTypes_shouldUseTheGenericCategory_whenProductIsUnknown() {
        ShopTypes generic = new ShopTypes(true, List.of("shop=general"), List.of("store"), List.of());
        when(productCategoryStore.findCategory("unobtainium")).thenReturn(Optional.empty());
        when(taxonomyService.resolveShopTypes("na")).thenReturn(generic);

        assertEquals(generic, productCategoryService.findShopTypes("unobtainium"));
    }

    @Test
    void findTaxonomyId_shouldReturnTheStoredIdUnchanged() {
        when(productCategoryStore.findCategory("ciocan")).thenReturn(Optional.of("ha-15"));

        assertEquals(Optional.of("ha-15"), productCategoryService.findTaxonomyId(" Ciocan "));
    }

    @Test
    void lookupCategory_shouldNormalize_beforeLookingUp() {
        when(productCategoryStore.findCategory("ciocan")).thenReturn(Optional.of("ha"));
        when(taxonomyService.toPlacesCategory("ha")).thenReturn(PlacesCategory.HARDWARE_STORE);

        productCategoryService.lookupCategory("  Ciocan  ");

        verify(productCategoryStore).findCategory("ciocan");
    }

    @Test
    void lookupCategory_shouldStripDiacritics_beforeLookingUp() {
        when(productCategoryStore.findCategory("paine")).thenReturn(Optional.of("fb"));
        when(taxonomyService.toPlacesCategory("fb")).thenReturn(PlacesCategory.SUPERMARKET);

        productCategoryService.lookupCategory("pâine");

        verify(productCategoryStore).findCategory("paine");
    }

    @Test
    void lookupCategory_shouldReturnEmpty_whenUnknown() {
        when(productCategoryStore.findCategory(anyString())).thenReturn(Optional.empty());

        Optional<String> result = productCategoryService.lookupCategory("unobtainium");

        assertTrue(result.isEmpty());
    }

    @Test
    void lookupCategory_shouldReturnEmpty_whenProductNullOrBlank() {
        assertTrue(productCategoryService.lookupCategory(null).isEmpty());
        assertTrue(productCategoryService.lookupCategory("  ").isEmpty());
        verify(productCategoryStore, never()).findCategory(anyString());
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
}
