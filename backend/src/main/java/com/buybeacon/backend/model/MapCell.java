package com.buybeacon.backend.model;

public record MapCell(int x, int y) {

    public static final int SIZE_METERS = 1_000;
    public static final int CORNER_DISTANCE_METERS = 750;

    private static final double METERS_PER_DEGREE = Math.toRadians(1) * 6_371_000;
    private static final double LATITUDE_STEP = SIZE_METERS / METERS_PER_DEGREE;
    private static final double MIN_LONGITUDE_SCALE = 0.01;

    public static MapCell of(double latitude, double longitude) {
        int y = (int) Math.floor(latitude / LATITUDE_STEP);
        return new MapCell((int) Math.floor(longitude / longitudeStep(y)), y);
    }

    public double centerLatitude() {
        return centerLatitude(y);
    }

    public double centerLongitude() {
        return (x + 0.5) * longitudeStep(y);
    }

    private static double centerLatitude(int y) {
        return (y + 0.5) * LATITUDE_STEP;
    }

    private static double longitudeStep(int y) {
        double scale = Math.cos(Math.toRadians(centerLatitude(y)));
        return LATITUDE_STEP / Math.max(MIN_LONGITUDE_SCALE, scale);
    }
}
