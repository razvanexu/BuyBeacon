package com.buybeacon.backend.service;

import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

record AddressOnMap(String street, String number, List<String> localities, String commune, String county,
                    List<String> districts, String postalCode) {

    private static final Set<String> WORDS_OFTEN_LEFT_OUT = Set.of("cel", "cea", "lui", "din", "de", "general",
            "colonel", "maior", "capitan", "locotenent", "doctor", "profesor", "academician", "inginer");
    private static final Map<String, String> SHORT_FORMS = Map.of("gen", "general", "col", "colonel",
            "mr", "maior", "cpt", "capitan", "lt", "locotenent", "dr", "doctor", "prof", "profesor",
            "acad", "academician", "ing", "inginer", "alex", "alexandru");
    private static final String SECTOR = "Sector ";
    private static final String CITY_REGION = "Zona Metropolitană";
    private static final int MAX_INITIALS = 2;
    private static final int MIN_COMMON_BEGINNING = 5;
    private static final int MAX_DIFFERENT_ENDING = 2;

    static AddressOnMap from(JsonNode address) {
        List<String> villages = text(address, "village", "hamlet").toList();
        List<String> towns = text(address, "city", "town").toList();
        Stream<String> districts = text(address, "city_district", "district", "suburb", "quarter", "neighbourhood");
        return new AddressOnMap(
                text(address, "road").findFirst().or(() -> text(address, "square").findFirst()).orElse(""),
                text(address, "house_number").findFirst().orElse(""),
                villages.isEmpty() ? towns : villages,
                Stream.concat(text(address, "municipality").filter(name -> !name.startsWith(CITY_REGION)),
                        villages.isEmpty() ? Stream.empty() : towns.stream()).findFirst().orElse(""),
                text(address, "county").findFirst().orElse(""),
                Stream.concat(villages.isEmpty() ? Stream.empty() : towns.stream(), districts).toList(),
                text(address, "postcode").findFirst().orElse(""));
    }

    private static Stream<String> text(JsonNode address, String... kinds) {
        return Arrays.stream(kinds).map(kind -> address.path(kind).asString("")).filter(name -> !name.isBlank());
    }

    boolean hasNumberOf(WrittenAddress written) {
        return written.hasOnlyNumber(street, number);
    }

    boolean fits(WrittenAddress written) {
        List<String> names = written.names(street);
        List<String> streetName = WrittenAddress.wordsWithoutKind(street);
        return written.canBeOn(street)
                && WrittenAddress.words(county).containsAll(written.county(street))
                && isCommune(written.commune(street))
                && written.sector().equals(written.sector().flatMap(any -> sector()))
                && IntStream.range(0, names.size()).anyMatch(start -> {
                    int end = endOfStreet(names, start, streetName);
                    return end > start && isTown(without(names, start, end));
                });
    }

    boolean isOnTheSameStreetAs(AddressOnMap other) {
        return street.equals(other.street) && localities.equals(other.localities)
                && commune.equals(other.commune) && county.equals(other.county) && sector().equals(other.sector());
    }

    private Optional<String> sector() {
        return districts.stream()
                .filter(name -> name.startsWith(SECTOR))
                .map(name -> name.substring(SECTOR.length()))
                .findFirst();
    }

    private boolean isCommune(List<String> written) {
        return commune.isEmpty() || Stream.of(localities, districts, List.of(commune))
                .flatMap(List::stream)
                .anyMatch(name -> WrittenAddress.words(name).containsAll(written));
    }

    private static int endOfStreet(List<String> names, int start, List<String> streetName) {
        int end = start;
        for (String word : streetName) {
            if (end < names.size() && isSameWord(names.get(end), word)) {
                end++;
            } else if (!WORDS_OFTEN_LEFT_OUT.contains(word)) {
                return start;
            }
        }
        return end;
    }

    private static List<String> without(List<String> names, int start, int end) {
        List<String> rest = new ArrayList<>(names);
        rest.subList(start, end).clear();
        return rest;
    }

    private static boolean isSameWord(String written, String onMap) {
        if (written.equals(onMap) || onMap.equals(SHORT_FORMS.get(written))) {
            return true;
        }
        if (written.length() <= MAX_INITIALS) {
            return Character.isLetter(written.charAt(0)) && onMap.startsWith(written);
        }
        int common = WrittenAddress.commonBeginning(written, onMap);
        return common >= MIN_COMMON_BEGINNING
                && Math.max(written.length(), onMap.length()) - common <= MAX_DIFFERENT_ENDING;
    }

    private boolean isTown(List<String> names) {
        List<String> known = Stream.of(localities, districts, List.of(commune, county))
                .flatMap(List::stream)
                .flatMap(name -> WrittenAddress.words(name).stream())
                .toList();
        return known.containsAll(names) && localities.stream().anyMatch(locality -> isLocality(names, locality));
    }

    private boolean isLocality(List<String> names, String locality) {
        List<String> countyName = WrittenAddress.words(county);
        return names.containsAll(WrittenAddress.words(locality)) || Arrays.stream(locality.split("-"))
                .map(WrittenAddress::words)
                .anyMatch(part -> names.containsAll(part) && !countyName.containsAll(part));
    }
}
