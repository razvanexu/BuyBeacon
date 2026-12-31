package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.AddressCheckDto;
import com.buybeacon.backend.dto.AddressPlaceDto;
import com.buybeacon.backend.dto.MapShopDto;
import com.buybeacon.backend.dto.StorePlaceDto;
import com.buybeacon.backend.service.AddressChecker;
import com.buybeacon.backend.service.AddressFinder;
import com.buybeacon.backend.service.CompanyAccess;
import com.buybeacon.backend.service.MapShopFinder;
import com.buybeacon.backend.service.StorePlaceFinder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/company/map")
@Tag(name = "Company map", description = "Helps the company admin place stores on the map")
public class CompanyMapController {

    private final AddressFinder addressFinder;
    private final AddressChecker addressChecker;
    private final MapShopFinder mapShopFinder;
    private final StorePlaceFinder storePlaceFinder;
    private final CompanyAccess companyAccess;

    public CompanyMapController(AddressFinder addressFinder, AddressChecker addressChecker,
                                MapShopFinder mapShopFinder, StorePlaceFinder storePlaceFinder,
                                CompanyAccess companyAccess) {
        this.addressFinder = addressFinder;
        this.addressChecker = addressChecker;
        this.mapShopFinder = mapShopFinder;
        this.storePlaceFinder = storePlaceFinder;
        this.companyAccess = companyAccess;
    }

    @GetMapping("/address")
    @Operation(summary = "Find an address",
            description = "Searches OpenStreetMap first, then Google when the street number is not there. "
                    + "A company can use Google at most 3 times a day.")
    @ApiResponse(responseCode = "200", description = "The place, exact or only close to the address")
    @ApiResponse(responseCode = "400", description = "Missing address, or longer than 255 characters")
    @ApiResponse(responseCode = "404", description = "Address not found")
    public AddressPlaceDto findAddress(@RequestParam(required = false) String text,
                                       JwtAuthenticationToken authentication) {
        return addressFinder.find(requireAdmin(authentication), text);
    }

    @GetMapping("/store-place")
    @Operation(summary = "Find the place of a store from its name and address",
            description = "Reads OpenStreetMap only, so many stores can be added one after another. "
                    + "The place is exact only when the address has a postal code that fits it.")
    @ApiResponse(responseCode = "200", description = "The place, exact or only close to the address")
    @ApiResponse(responseCode = "400", description = "Missing name or address, or longer than 255 characters")
    @ApiResponse(responseCode = "404", description = "Address not found")
    @ApiResponse(responseCode = "503", description = "OpenStreetMap cannot be read now")
    public StorePlaceDto findStorePlace(@RequestParam(required = false) String name,
                                        @RequestParam(required = false) String address,
                                        JwtAuthenticationToken authentication) {
        requireAdmin(authentication);
        return storePlaceFinder.find(name, address);
    }

    @GetMapping("/address-check")
    @Operation(summary = "Compare a written address with a place chosen on the map",
            description = "Reads OpenStreetMap only. Nothing is reported when the map does not know the place.")
    @ApiResponse(responseCode = "200", description = "The difference, if any")
    @ApiResponse(responseCode = "400", description = "Missing address or invalid coordinates")
    public AddressCheckDto checkAddress(@RequestParam(required = false) String text,
                                        @RequestParam(required = false) Double latitude,
                                        @RequestParam(required = false) Double longitude,
                                        JwtAuthenticationToken authentication) {
        requireAdmin(authentication);
        return addressChecker.check(text, latitude, longitude);
    }

    @GetMapping("/shops")
    @Operation(summary = "List the map shops around a place",
            description = "At most 20 shops from OpenStreetMap within 150 m: first the ones with a name like the "
                    + "given one, then the closest.")
    @ApiResponse(responseCode = "200", description = "The shops, possibly none")
    @ApiResponse(responseCode = "400", description = "Missing or invalid coordinates")
    @ApiResponse(responseCode = "503", description = "OpenStreetMap cannot be read now")
    public List<MapShopDto> findShops(@RequestParam(required = false) Double latitude,
                                      @RequestParam(required = false) Double longitude,
                                      @RequestParam(required = false) String name,
                                      JwtAuthenticationToken authentication) {
        requireAdmin(authentication);
        return mapShopFinder.findAround(latitude, longitude, name);
    }

    private long requireAdmin(JwtAuthenticationToken authentication) {
        return companyAccess.requireAdmin(CompanySessions.from(authentication));
    }
}
