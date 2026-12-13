package com.buybeacon.backend.service;

public interface ProductLimitService {

    int maxProducts(boolean loggedIn);

    void checkLimit(int productCount, boolean loggedIn);
}
