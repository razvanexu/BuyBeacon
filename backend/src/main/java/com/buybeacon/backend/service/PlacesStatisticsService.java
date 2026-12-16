package com.buybeacon.backend.service;

import com.buybeacon.backend.model.PlacesSearchStatistics;
import com.buybeacon.backend.model.ShopTypes;

public interface PlacesStatisticsService {

    void record(ShopTypes shopTypes, PlacesSearchStatistics statistics);
}
