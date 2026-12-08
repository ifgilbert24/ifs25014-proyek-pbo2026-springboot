package org.delcom.proyek.usecase;

import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionCategories;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.ITransactionRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Imports business/cashflow CSV rows and loads a ready-to-analyze UMKM sample dataset.
 */
public class CsvImportUseCase {

    public static final int MAX_IMPORT_ROWS = 500;
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final ITransactionRepository transactionRepository;
    private final Clock clock;

    public CsvImportUseCase(ITransactionRepository transactionRepository, Clock clock) {
        this.transactionRepository = Objects.requireNonNull(
                transactionRepository, "transactionRepository tidak boleh null");
        this.clock = Objects.requireNonNull(clock, "clock tidak boleh null");
    }

    /**
     * Parses, atomically validates, and persists up to 500 CSV rows into {@code userId}'s dataset.
     * Expected columns: {@code tanggal,deskripsi,kategori,tipe,nominal}.
     */
    public int importCsv(int userId, String csvContent) throws ValidationException {
        validateUserId(userId);
        if (csvContent == null || csvContent.isBlank()) {
            throw new ValidationException("Berkas atau teks CSV tidak boleh kosong.");
        }

        List<String> lines = new ArrayList<>();
        for (String rawLine : csvContent.replace("\uFEFF", "").split("\\r?\\n")) {
            String trimmed = rawLine.trim();
            if (!trimmed.isEmpty()) {
                lines.add(trimmed);
            }
        }

        String firstLine = lines.getFirst();
        char delimiter = firstLine.indexOf(';') >= 0 && firstLine.indexOf(',') < 0 ? ';' : ',';
        List<String> firstCols = parseCsvLine(firstLine, delimiter);
        int startIndex = isHeaderRow(firstCols) ? 1 : 0;

        int dataRows = lines.size() - startIndex;
        if (dataRows <= 0) {
            throw new ValidationException("CSV tidak memiliki baris data transaksi.");
        }
        if (dataRows > MAX_IMPORT_ROWS) {
            throw new ValidationException("Maksimal " + MAX_IMPORT_ROWS + " baris per impor CSV.");
        }

        List<Transaction> parsed = new ArrayList<>(dataRows);
        for (int i = startIndex; i < lines.size(); i++) {
            int rowNumber = i + 1;
            List<String> cols = parseCsvLine(lines.get(i), delimiter);
            if (cols.size() < 5) {
                throw new ValidationException(
                        "Baris " + rowNumber + ": wajib 5 kolom (tanggal,deskripsi,kategori,tipe,nominal)."
                );
            }
            LocalDateTime createdAt = parseTimestamp(cols.get(0), rowNumber);
            String description = cols.get(1).trim();
            if (description.isEmpty()) {
                throw new ValidationException("Baris " + rowNumber + ": deskripsi wajib diisi.");
            }
            String category = TransactionCategories.normalize(cols.get(2));
            TransactionType type = parseType(cols.get(3), rowNumber);
            long amount = parseAmount(cols.get(4), rowNumber);
            parsed.add(new Transaction(0, userId, description, amount, type, category, null, createdAt));
        }

        for (Transaction tx : parsed) {
            transactionRepository.save(tx);
        }
        return parsed.size();
    }

    /**
     * Inserts a 15-row sample UMKM business dataset spanning the current and prior two months.
     */
    public int loadSampleBusinessDataset(int userId) throws ValidationException {
        validateUserId(userId);
        LocalDate today = LocalDate.now(clock);
        LocalDate month1 = today.minusMonths(1).withDayOfMonth(1);
        LocalDate month2 = today.minusMonths(2).withDayOfMonth(1);

        List<Transaction> samples = List.of(
                sample(userId, "Penjualan Paket Bisnis Pro", 12_500_000L, TransactionType.INCOME, "Penjualan", today.withDayOfMonth(1).atTime(10, 0)),
                sample(userId, "Penjualan Retail Online", 8_400_000L, TransactionType.INCOME, "Penjualan", today.atTime(14, 30)),
                sample(userId, "Langganan Klien Enterprise", 6_200_000L, TransactionType.INCOME, "Bisnis", today.atTime(16, 0)),
                sample(userId, "Pembelian Bahan Baku Produksi", 4_300_000L, TransactionType.EXPENSE, "Operasional", today.withDayOfMonth(1).atTime(9, 15)),
                sample(userId, "Biaya Logistik & Pengiriman", 1_650_000L, TransactionType.EXPENSE, "Logistik", today.atTime(11, 20)),
                sample(userId, "Kampanye Iklan Digital", 2_100_000L, TransactionType.EXPENSE, "Pemasaran", today.atTime(13, 45)),
                sample(userId, "Tagihan Cloud & Internet", 950_000L, TransactionType.EXPENSE, "Tagihan", today.atTime(15, 10)),
                sample(userId, "Konsumsi Rapat Klien", 480_000L, TransactionType.EXPENSE, "Makanan", today.atTime(12, 30)),
                sample(userId, "Penjualan Paket Bisnis Pro", 10_200_000L, TransactionType.INCOME, "Penjualan", month1.plusDays(4).atTime(10, 0)),
                sample(userId, "Penjualan Retail Online", 7_100_000L, TransactionType.INCOME, "Penjualan", month1.plusDays(14).atTime(15, 0)),
                sample(userId, "Pembelian Bahan Baku Produksi", 3_900_000L, TransactionType.EXPENSE, "Operasional", month1.plusDays(6).atTime(9, 0)),
                sample(userId, "Biaya Logistik & Pengiriman", 1_400_000L, TransactionType.EXPENSE, "Logistik", month1.plusDays(16).atTime(11, 0)),
                sample(userId, "Kampanye Iklan Digital", 1_850_000L, TransactionType.EXPENSE, "Pemasaran", month1.plusDays(19).atTime(14, 0)),
                sample(userId, "Penjualan Paket Bisnis Pro", 14_800_000L, TransactionType.INCOME, "Penjualan", month2.plusDays(7).atTime(10, 30)),
                sample(userId, "Pembelian Bahan Baku Produksi", 4_750_000L, TransactionType.EXPENSE, "Operasional", month2.plusDays(11).atTime(10, 0))
        );

        for (Transaction tx : samples) {
            transactionRepository.save(tx);
        }
        return samples.size();
    }

    private static Transaction sample(
            int userId,
            String description,
            long amount,
            TransactionType type,
            String category,
            LocalDateTime createdAt
    ) {
        return new Transaction(0, userId, description, amount, type, category, null, createdAt);
    }

    private static void validateUserId(int userId) throws ValidationException {
        if (userId <= 0) {
            throw new ValidationException("ID pengguna tidak valid.");
        }
    }

    private static boolean isHeaderRow(List<String> cols) {
        String first = cols.getFirst().trim().toLowerCase(Locale.ROOT);
        return "tanggal".equals(first) || "date".equals(first);
    }

    private LocalDateTime parseTimestamp(String raw, int rowNumber) throws ValidationException {
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return LocalDateTime.now(clock);
        }
        try {
            if (trimmed.length() == 10) {
                return LocalDate.parse(trimmed).atTime(12, 0);
            }
            return LocalDateTime.parse(trimmed, DATE_TIME_FORMAT);
        } catch (DateTimeParseException ex) {
            throw new ValidationException(
                    "Baris " + rowNumber + ": format tanggal harus YYYY-MM-DD atau YYYY-MM-DD HH:mm."
            );
        }
    }

    private static TransactionType parseType(String raw, int rowNumber) throws ValidationException {
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "INCOME", "PEMASUKAN", "MASUK", "OMZET", "PENJUALAN" -> TransactionType.INCOME;
            case "EXPENSE", "PENGELUARAN", "KELUAR", "BIAYA" -> TransactionType.EXPENSE;
            default -> throw new ValidationException(
                    "Baris " + rowNumber + ": tipe harus INCOME/PEMASUKAN atau EXPENSE/PENGELUARAN."
            );
        };
    }

    private static long parseAmount(String raw, int rowNumber) throws ValidationException {
        String normalized = raw.replaceAll("(?i)rp|[\\s.,]", "");
        try {
            return FinanceUseCase.parseAmountText(normalized);
        } catch (ValidationException ex) {
            throw new ValidationException("Baris " + rowNumber + ": " + ex.getMessage());
        }
    }

    private static List<String> parseCsvLine(String line, char delimiter) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                inQuotes = !inQuotes;
            } else if (ch == delimiter && !inQuotes) {
                fields.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        fields.add(current.toString().trim());
        return fields;
    }
}
