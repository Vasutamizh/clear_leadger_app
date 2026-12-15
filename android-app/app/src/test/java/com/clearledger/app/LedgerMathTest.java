package com.clearledger.app;

import static org.junit.Assert.assertEquals;

import com.clearledger.app.data.entity.AccountEntity;
import com.clearledger.app.data.entity.TransactionEntity;
import com.clearledger.app.model.AccountType;
import com.clearledger.app.model.TransactionType;
import com.clearledger.app.util.CurrencyFormatter;
import com.clearledger.app.util.DataExchangeService;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.Test;

public class LedgerMathTest {

    @Test
    public void netWorthSubtractsLiabilitiesFromAssets() {
        var checking = new AccountEntity("Checking", AccountType.ASSET_BANK, "USD", 500_00L, "Bank", 0L);
        var savings = new AccountEntity("Savings", AccountType.ASSET_INVESTMENT, "USD", 1_500_00L, "Bank", 0L);
        var card = new AccountEntity("Credit Card", AccountType.LIABILITY_CREDIT_CARD, "USD", 250_00L, "Card", 0L);

        long assets = checking.balanceMinorUnits + savings.balanceMinorUnits;
        long liabilities = card.balanceMinorUnits;
        long netWorth = assets - liabilities;

        assertEquals(2_000_00L, assets);
        assertEquals(250_00L, liabilities);
        assertEquals(1_750_00L, netWorth);
    }

    @Test
    public void csvRoundTripHandlesQuotedCommas() {
        String raw = "id,type,amountMinorUnits,accountName,toAccountName,category,note,occurredAtIso\n"
                + "1,EXPENSE,1299,Primary Checking,,Groceries,\"Apples, bread, milk\",2026-12-15T10:00:00Z\n";

        List<TransactionEntity> parsed = DataExchangeService.parseTransactionsCsv(
                raw,
                Map.of("primary checking", 10L),
                10L
        );

        assertEquals(1, parsed.size());
        assertEquals(TransactionType.EXPENSE, parsed.get(0).type);
        assertEquals(1299L, parsed.get(0).amountMinorUnits);
        assertEquals("Apples, bread, milk", parsed.get(0).note);
    }

    @Test
    public void minorUnitParserSupportsDecimals() {
        long cents = CurrencyFormatter.parseMajorToMinorUnits("1,245.50", "USD");
        assertEquals(124_550L, cents);
        String formatted = CurrencyFormatter.formatMinorUnits(cents, "USD", Locale.US);
        assertEquals("$1,245.50", formatted);
    }
}
