package com.buybeacon.backend.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "Malformed or missing request body."),
    PRODUCT_NAME_REQUIRED(HttpStatus.BAD_REQUEST, "Product name must not be blank"),
    PRODUCT_NAME_TOO_LONG(HttpStatus.BAD_REQUEST, "Product name must have at most 255 characters."),
    UNKNOWN_CATEGORY(HttpStatus.BAD_REQUEST, "Unknown category code"),
    INVALID_SETTING(HttpStatus.BAD_REQUEST, "The value is not allowed for this setting."),
    INVALID_MAPPING(HttpStatus.BAD_REQUEST, "The category mapping is not valid."),
    INVALID_COMPANY(HttpStatus.BAD_REQUEST, "The company name must have 1 to 255 characters."),
    INVALID_MANAGER(HttpStatus.BAD_REQUEST, "The manager name must have 1 to 100 characters."),
    INVALID_PHONE(HttpStatus.BAD_REQUEST, "The phone number is not valid."),
    INVALID_STOCK_DAYS(HttpStatus.BAD_REQUEST, "The stock limit must have 0 to 365 days."),
    MAP_SHOP_NOT_NEARBY(HttpStatus.BAD_REQUEST, "The map shop is not near the place of the store."),
    INVALID_STORE(HttpStatus.BAD_REQUEST, "The store details are not valid."),
    INVALID_PRODUCT_FILE(HttpStatus.BAD_REQUEST, "The product file is not valid."),
    EMPTY_PRODUCT_FILE(HttpStatus.BAD_REQUEST,
            "The product file has no products. Use removeAll=true to remove all products of the store."),
    PRODUCT_FILE_NOT_UTF8(HttpStatus.BAD_REQUEST, "The product file must be saved as CSV UTF-8."),
    PRODUCT_FILE_TOO_LARGE(HttpStatus.BAD_REQUEST, "The product file is too large."),
    INVALID_PRODUCT_ROWS(HttpStatus.BAD_REQUEST, "Some rows are not valid. Nothing was saved."),
    CREDENTIALS_REQUIRED(HttpStatus.BAD_REQUEST, "Email and password are required."),
    INVALID_EMAIL(HttpStatus.BAD_REQUEST, "Email address is not valid."),
    PASSWORD_TOO_SHORT(HttpStatus.BAD_REQUEST, "Password must have at least 8 characters."),
    PASSWORD_TOO_LONG(HttpStatus.BAD_REQUEST, "Password must have at most 72 bytes."),
    PASSWORD_UNCHANGED(HttpStatus.BAD_REQUEST, "The new password must be different from the current one."),
    WRONG_CURRENT_PASSWORD(HttpStatus.BAD_REQUEST, "The current password is wrong."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid email or password."),
    INVALID_API_KEY(HttpStatus.UNAUTHORIZED, "The API key is missing, wrong or stopped."),
    LOGIN_REQUIRED(HttpStatus.UNAUTHORIZED, "Login required or session expired."),
    ACCOUNT_DISABLED(HttpStatus.FORBIDDEN, "This account is disabled."),
    EMAIL_NOT_CONFIRMED(HttpStatus.FORBIDDEN, "Email confirmation is required."),
    INVALID_CODE(HttpStatus.BAD_REQUEST, "The code is invalid."),
    CODE_EXPIRED(HttpStatus.BAD_REQUEST, "The code has expired."),
    INVALID_LINK(HttpStatus.BAD_REQUEST, "The link is wrong, used or expired."),
    EMAIL_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Email delivery is unavailable."),
    FEATURE_DISABLED(HttpStatus.FORBIDDEN, "Account emails are disabled."),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "This account is not allowed to do this."),
    PRODUCT_LIMIT_EXCEEDED(HttpStatus.FORBIDDEN, "Too many products."),
    PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND, "The product is not in the list."),
    CITY_AMBIGUOUS(HttpStatus.BAD_REQUEST, "More than one city matches."),
    CITY_NOT_FOUND(HttpStatus.NOT_FOUND, "City not found."),
    ADDRESS_NOT_FOUND(HttpStatus.NOT_FOUND, "Address not found."),
    SHOP_NOT_FOUND(HttpStatus.NOT_FOUND, "There is no shop with this ID."),
    CHAIN_NOT_FOUND(HttpStatus.NOT_FOUND, "There is no store chain with this ID."),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "There is no account with this ID."),
    COMPANY_NOT_FOUND(HttpStatus.NOT_FOUND, "There is no company with this ID."),
    STORE_NOT_FOUND(HttpStatus.NOT_FOUND, "There is no store with this ID."),
    MANAGER_NOT_FOUND(HttpStatus.NOT_FOUND, "The company has no such store manager."),
    NO_PRODUCTS_TO_COPY(HttpStatus.CONFLICT, "The other store has no products."),
    MAPPING_NOT_FOUND(HttpStatus.NOT_FOUND, "The category has no mapping of its own."),
    PRODUCT_ALREADY_IN_LIST(HttpStatus.CONFLICT, "The product is already in the list."),
    EMAIL_ALREADY_USED(HttpStatus.CONFLICT, "An account with this email already exists."),
    STORE_ALREADY_ADDED(HttpStatus.CONFLICT, "The company already has a store with this shop ID."),
    STORE_CHANGED(HttpStatus.CONFLICT, "The store changed meanwhile. Check it again."),
    NEWER_PRODUCTS_UPLOADED(HttpStatus.CONFLICT, "Other products were saved for this store meanwhile."),
    API_KEY_EXISTS(HttpStatus.CONFLICT, "The store already has an API key. Use replace=true to replace it."),
    STORE_DISABLED(HttpStatus.CONFLICT, "An admin disabled this store, so its company cannot delete it."),
    STORE_ALREADY_CLAIMED(HttpStatus.CONFLICT, "This map shop already belongs to a store of another company."),
    CANNOT_CHANGE_OWN_ACCOUNT(HttpStatus.CONFLICT, "Admins cannot change their own role or status."),
    CANNOT_DELETE_GENERIC_MAPPING(HttpStatus.CONFLICT, "The generic mapping cannot be deleted."),
    TOO_MANY_ATTEMPTS(HttpStatus.TOO_MANY_REQUESTS, "Too many failed attempts. Try again later."),
    SHOP_DETAILS_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "The shop details cannot be read now. Try again later."),
    MAP_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "OpenStreetMap cannot be read now. Try again later."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected internal server error occurred.");

    private final HttpStatus httpStatus;
    private final String message;

    ErrorCode(HttpStatus httpStatus, String message) {
        this.httpStatus = httpStatus;
        this.message = message;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public String getMessage() {
        return message;
    }
}
