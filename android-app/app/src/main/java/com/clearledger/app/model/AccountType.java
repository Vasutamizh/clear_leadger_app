package com.clearledger.app.model;

public enum AccountType {
    ASSET_CASH(false),
    ASSET_BANK(false),
    ASSET_INVESTMENT(false),
    LIABILITY_CREDIT_CARD(true),
    LIABILITY_LOAN(true);

    private final boolean liability;

    AccountType(boolean liability) {
        this.liability = liability;
    }

    public boolean isLiability() {
        return liability;
    }
}
