package com.buybeacon.backend.model;

import java.time.Instant;

public record ProductsVersion(Integer locationVersion, Instant uploadedAt) {
}
