package com.clearledger.app.util;

import android.content.Context;
import android.net.Uri;
import androidx.annotation.NonNull;
import com.clearledger.app.BuildConfig;
import com.clearledger.app.data.LedgerRepository;
import com.clearledger.app.data.entity.AccountEntity;
import com.clearledger.app.data.entity.LoanReceivableEntity;
import com.clearledger.app.data.entity.TransactionEntity;
import com.clearledger.app.model.TransactionType;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class DataExchangeService {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static class LedgerBackup {
        public int schemaVersion = BuildConfig.BACKUP_SCHEMA_VERSION;
        public long exportedAtEpochMs;
        public List<AccountEntity> accounts = List.of();
        public List<TransactionEntity> transactions = List.of();
        public List<LoanReceivableEntity> loansAndReceivables = List.of();
    }

    public record ImportResult(int importedAccounts, int importedTransactions, int importedLoans) {}

    private DataExchangeService() {}

    public static void exportJsonBackup(
            @NonNull Context context,
            @NonNull Uri destinationUri,
            @NonNull LedgerRepository repository
    ) throws IOException {
        LedgerBackup backup = new LedgerBackup();
        backup.exportedAtEpochMs = System.currentTimeMillis();
        backup.accounts = repository.getAccountsSnapshotSync();
        backup.transactions = repository.getTransactionsSnapshotSync();
        backup.loansAndReceivables = repository.getLoansSnapshotSync();

        String json = GSON.toJson(backup);
        try (OutputStream out = context.getContentResolver().openOutputStream(destinationUri)) {
            if (out == null) throw new IOException("Unable to open output stream");
            out.write(json.getBytes(StandardCharsets.UTF_8));
        }
    }

    @NonNull
    public static ImportResult importJsonBackup(
            @NonNull Context context,
            @NonNull Uri sourceUri,
            @NonNull LedgerRepository repository
    ) throws IOException {
        String raw = readAllText(context, sourceUri);
        LedgerBackup backup = GSON.fromJson(raw, LedgerBackup.class);
        if (backup == null || backup.accounts == null) {
            throw new IOException("Invalid ClearLedger JSON backup format");
        }
        List<AccountEntity> accounts = backup.accounts;
        List<TransactionEntity> txs = backup.transactions != null ? backup.transactions : List.of();
        List<LoanReceivableEntity> loans = backup.loansAndReceivables != null ? backup.loansAndReceivables : List.of();

        repository.replaceAllFromBackupSync(accounts, txs, loans);
        return new ImportResult(accounts.size(), txs.size(), loans.size());
    }

    public static void exportTransactionsCsv(
            @NonNull Context context,
            @NonNull Uri destinationUri,
            @NonNull LedgerRepository repository
    ) throws IOException {
        List<AccountEntity> accounts = repository.getAccountsSnapshotSync();
        List<TransactionEntity> txs = repository.getTransactionsSnapshotSync();
        Map<Long, String> accountNames = new HashMap<>();
        for (AccountEntity a : accounts) {
            accountNames.put(a.id, a.name);
        }

        StringBuilder sb = new StringBuilder();
        sb.append("id,type,amountMinorUnits,accountName,toAccountName,category,note,occurredAtIso\n");
        for (TransactionEntity tx : txs) {
            String fromName = accountNames.getOrDefault(tx.accountId, "");
            String toName = tx.toAccountId != null ? accountNames.getOrDefault(tx.toAccountId, "") : "";
            sb.append(tx.id).append(',')
                    .append(escapeCsv(tx.type.name())).append(',')
                    .append(tx.amountMinorUnits).append(',')
                    .append(escapeCsv(fromName)).append(',')
                    .append(escapeCsv(toName)).append(',')
                    .append(escapeCsv(tx.category)).append(',')
                    .append(escapeCsv(tx.note)).append(',')
                    .append(escapeCsv(Instant.ofEpochMilli(tx.occurredAtEpochMs).toString()))
                    .append('\n');
        }

        try (OutputStream out = context.getContentResolver().openOutputStream(destinationUri)) {
            if (out == null) throw new IOException("Unable to open CSV output stream");
            out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    @NonNull
    public static ImportResult importTransactionsCsv(
            @NonNull Context context,
            @NonNull Uri sourceUri,
            @NonNull LedgerRepository repository
    ) throws IOException {
        String content = readAllText(context, sourceUri);
        List<AccountEntity> existingAccounts = repository.getAccountsSnapshotSync();
        Map<String, Long> nameToId = new HashMap<>();
        for (AccountEntity a : existingAccounts) {
            nameToId.put(a.name.trim().toLowerCase(), a.id);
        }
        long fallbackAccountId = existingAccounts.isEmpty() ? -1L : existingAccounts.get(0).id;

        List<TransactionEntity> parsed = parseTransactionsCsv(content, nameToId, fallbackAccountId);
        if (!parsed.isEmpty()) {
            repository.appendTransactionsSync(parsed);
        }
        return new ImportResult(0, parsed.size(), 0);
    }

    @NonNull
    public static List<TransactionEntity> parseTransactionsCsv(
            @NonNull String csvContent,
            @NonNull Map<String, Long> accountNameToId,
            long fallbackAccountId
    ) {
        List<TransactionEntity> result = new ArrayList<>();
        String[] lines = csvContent.split("\\r?\\n");
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            List<String> cols = splitCsvLine(line);
            if (cols.size() < 7) continue;

            TransactionType type = TransactionType.valueOf(cols.get(1).trim().toUpperCase());
            long amountMinor = Long.parseLong(cols.get(2).trim());
            long fromId = accountNameToId.getOrDefault(cols.get(3).trim().toLowerCase(), fallbackAccountId);
            if (fromId <= 0) continue;

            String toName = cols.get(4).trim().toLowerCase();
            Long toId = toName.isEmpty() ? null : accountNameToId.get(toName);
            String category = cols.get(5).trim();
            String note = cols.get(6).trim();
            long epochMs = cols.size() >= 8 && !cols.get(7).isBlank()
                    ? Instant.parse(cols.get(7).trim()).toEpochMilli()
                    : System.currentTimeMillis();

            result.add(new TransactionEntity(type, amountMinor, fromId, toId, category, note, epochMs));
        }
        return result;
    }

    @NonNull
    public static String escapeCsv(@NonNull String value) {
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    @NonNull
    public static List<String> splitCsvLine(@NonNull String line) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == ',' && !inQuotes) {
                tokens.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        tokens.add(current.toString());
        return tokens;
    }

    @NonNull
    private static String readAllText(@NonNull Context context, @NonNull Uri uri) throws IOException {
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Unable to read selected file");
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        }
    }
}
