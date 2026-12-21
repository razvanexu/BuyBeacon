package com.buybeacon.backend.service;

import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

record CityBoundary(double latitude, double longitude, int radiusMeters) {
    private record Point(double lat, double lon) {
        static Point read(JsonNode node) {
            if (!node.path("lat").isNumber() || !node.path("lon").isNumber()) {
                throw new IllegalStateException("Missing boundary coordinate");
            }
            return new Point(node.path("lat").asDouble(), node.path("lon").asDouble());
        }
    }

    static CityBoundary from(JsonNode relation) {
        Point center = null;
        Point label = null;
        var vertices = new ArrayList<Point>();
        Set<Point> open = new HashSet<>();
        double south = 90, north = -90, west = 180, east = -180;
        for (JsonNode member : relation.path("members")) {
            String role = member.path("role").asString();
            if (member.path("type").asString().equals("node")) {
                if (role.equals("admin_centre")) center = Point.read(member);
                if (role.equals("label")) label = Point.read(member);
            }
            if (!role.equals("outer")) continue;
            JsonNode geometry = member.path("geometry");
            if (!geometry.isArray() || geometry.size() < 2) {
                throw new IllegalStateException("Incomplete city boundary");
            }
            // A boundary can be split into unordered ways with either orientation.
            toggle(open, Point.read(geometry.get(0)));
            toggle(open, Point.read(geometry.get(geometry.size() - 1)));
            for (JsonNode node : geometry) {
                Point point = Point.read(node);
                south = Math.min(south, point.lat);
                north = Math.max(north, point.lat);
                west = Math.min(west, point.lon);
                east = Math.max(east, point.lon);
                vertices.add(point);
            }
        }
        if (!open.isEmpty() || vertices.size() < 4 || south >= north || west >= east) {
            throw new IllegalStateException("Unclosed city boundary");
        }
        if (center == null) center = label;
        if (center == null) center = new Point((south + north) / 2, (west + east) / 2);

        double radius = 0;
        for (Point vertex : vertices) {
            radius = Math.max(radius, distance(center.lat, center.lon, vertex.lat, vertex.lon));
        }
        return new CityBoundary(center.lat, center.lon, (int) Math.ceil(radius));
    }

    private static void toggle(Set<Point> open, Point point) {
        if (!open.add(point)) open.remove(point);
    }

    static double distance(double lat, double lon, double y, double x) {
        double a = Math.pow(Math.sin(Math.toRadians(y - lat) / 2), 2)
                + Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(y))
                * Math.pow(Math.sin(Math.toRadians(x - lon) / 2), 2);
        return 12742000 * Math.asin(Math.sqrt(a));
    }
}
