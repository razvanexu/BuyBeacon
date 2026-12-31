package com.buybeacon.backend.service;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.entity.Company;
import com.buybeacon.backend.entity.CompanyAccount;
import com.buybeacon.backend.entity.Store;
import com.buybeacon.backend.model.StoreDetails;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import com.buybeacon.backend.repository.CompanyRepository;
import com.buybeacon.backend.repository.StoreRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

@SpringBootTest
@Transactional
class UniqueKeysIntegrationTest {

    private static final String SHOP_ID = "osm:node:987654321";
    private static final String EMAIL = "unique-keys@example.com";

    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private CompanyAccountRepository accountRepository;
    @Autowired
    private StoreRepository storeRepository;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    @Test
    void duplicateMapShopOfACompanyIsRecognised() {
        Company company = company();
        storeRepository.saveAndFlush(disabledStore(company));

        assertOnlyViolates(() -> storeRepository.saveAndFlush(disabledStore(company)), UniqueKeys.COMPANY_SHOP);
    }

    @Test
    void mapShopOfAnotherCompanyIsRecognised() {
        storeRepository.saveAndFlush(store(company(), "Colț"));

        assertOnlyViolates(() -> storeRepository.saveAndFlush(store(company(), "Colț")), UniqueKeys.ACTIVE_SHOP);
    }

    @Test
    void duplicateCompanyEmailIsRecognised() {
        accountRepository.saveAndFlush(CompanyAccount.admin(company(), EMAIL, "hash", Instant.now()));
        CompanyAccount second = CompanyAccount.admin(company(), EMAIL, "hash", Instant.now());

        assertOnlyViolates(() -> accountRepository.saveAndFlush(second), UniqueKeys.COMPANY_EMAIL);
    }

    @Test
    void otherDataErrorsAreNotTakenForDuplicates() {
        Store tooLong = store(company(), "A".repeat(256));

        assertOnlyViolates(() -> storeRepository.saveAndFlush(tooLong), null);
    }

    private void assertOnlyViolates(Runnable save, String expectedKey) {
        DataIntegrityViolationException error =
                catchThrowableOfType(DataIntegrityViolationException.class, save::run);

        assertThat(error).isNotNull();
        for (String key : new String[]{UniqueKeys.COMPANY_EMAIL, UniqueKeys.COMPANY_SHOP, UniqueKeys.ACTIVE_SHOP}) {
            assertThat(UniqueKeys.isViolated(error, key)).as(key).isEqualTo(key.equals(expectedKey));
        }
    }

    private Company company() {
        return companyRepository.saveAndFlush(new Company("Firma", Instant.now()));
    }

    private Store disabledStore(Company company) {
        Store store = store(company, "Colț");
        store.disable("Nu există", Instant.now());
        return store;
    }

    private Store store(Company company, String name) {
        return new Store(company, new StoreDetails(name, "Str. Mare 1", 44.45, 26.07, SHOP_ID), Instant.now());
    }
}
