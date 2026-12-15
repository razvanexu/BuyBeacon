package com.buybeacon.backend.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class MapCellTest {

    @ParameterizedTest
    @CsvSource({"44.4560,26.0730", "43.6200,22.7000", "48.2600,26.9000", "0,0", "-33.9,-70.6", "90,180", "-90,-180"})
    void centerBelongsToTheSameCell(double latitude, double longitude) {
        MapCell cell = MapCell.of(latitude, longitude);

        assertThat(MapCell.of(cell.centerLatitude(), cell.centerLongitude())).isEqualTo(cell);
    }

    @Test
    void everyPointIsCloserToTheCenterThanTheCornerDistance() {
        double farthest = 0;
        for (double latitude = 44.40; latitude < 44.43; latitude += 0.0003) {
            for (double longitude = 26.05; longitude < 26.09; longitude += 0.0003) {
                MapCell cell = MapCell.of(latitude, longitude);
                farthest = Math.max(farthest,
                        distanceMeters(latitude, longitude, cell.centerLatitude(), cell.centerLongitude()));
            }
        }

        assertThat(farthest).isBetween(650.0, (double) MapCell.CORNER_DISTANCE_METERS);
    }

    @Test
    void neighbouringCellsAreOneKilometreApart() {
        MapCell cell = MapCell.of(44.4560, 26.0730);
        MapCell east = new MapCell(cell.x() + 1, cell.y());
        MapCell north = new MapCell(cell.x(), cell.y() + 1);

        assertThat(distanceMeters(cell.centerLatitude(), cell.centerLongitude(),
                east.centerLatitude(), east.centerLongitude())).isBetween(999.0, 1001.0);
        assertThat(distanceMeters(cell.centerLatitude(), 0, north.centerLatitude(), 0)).isBetween(999.0, 1001.0);
    }

    private double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double x = Math.toRadians(lon2 - lon1) * Math.cos(Math.toRadians((lat1 + lat2) / 2));
        double y = Math.toRadians(lat2 - lat1);
        return Math.hypot(x, y) * 6_371_000;
    }
}
