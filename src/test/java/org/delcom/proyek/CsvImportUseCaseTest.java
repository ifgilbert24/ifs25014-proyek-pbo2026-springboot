package org.delcom.proyek;

import org.delcom.proyek.adapter.repository.TransactionRepository;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.usecase.CsvImportUseCase;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CsvImportUseCaseTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-12-08T05:00:00Z"),
            ZoneId.of("Asia/Jakarta")
    );

    @Test
    void importsCommaSemicolonQuotedAndSampleBusinessRows() throws Exception {
        TransactionRepository repo = new TransactionRepository();
        CsvImportUseCase useCase = new CsvImportUseCase(repo, FIXED_CLOCK);

        String commaCsv = """
                \uFEFFtanggal,deskripsi,kategori,tipe,nominal
                2026-12-01,"Penjualan, Paket Pro",Penjualan,INCOME,"Rp 12.500.000"
                2026-12-02 09:30,Biaya Ekspedisi,Logistik,EXPENSE,350000
                ,Kas Masuk Harian,,OMZET,100000
                """;
        int importedComma = useCase.importCsv(1, commaCsv);
        assertEquals(3, importedComma);

        String semicolonNoHeader = """
                date;deskripsi;kategori;tipe;nominal
                2026-12-03;Beli Bahan;Operasional;BIAYA;250000
                """;
        assertEquals(1, useCase.importCsv(1, semicolonNoHeader));

        String withoutHeader = """
                2026-12-04,Penjualan Eceran,Penjualan,PENJUALAN,500000
                2026-12-04,Bayar Kurir,Logistik,KELUAR,50000
                2026-12-04,Bonus Mitra,Bisnis,MASUK,200000
                2026-12-04,Bayar Sewa,Operasional,PENGELUARAN,1000000
                2026-12-04,Omzet Tambahan,Penjualan,PEMASUKAN,300000
                """;
        assertEquals(5, useCase.importCsv(1, withoutHeader));

        String commaWithSemicolonAndBlankLine = """
                2026-12-05,Bayar;Cicilan,Tagihan,EXPENSE,100000

                2026-12-05,Bonus,Bisnis,INCOME,50000
                """;
        assertEquals(2, useCase.importCsv(1, commaWithSemicolonAndBlankLine));

        List<Transaction> userRows = repo.findByUserId(1);
        assertEquals(11, userRows.size());
        assertEquals(TransactionType.INCOME, userRows.stream()
                .filter(t -> t.getDescription().equals("Penjualan, Paket Pro"))
                .findFirst().orElseThrow().getType());

        int sampleCount = useCase.loadSampleBusinessDataset(2);
        assertEquals(15, sampleCount);
        assertEquals(15, repo.findByUserId(2).size());
    }

    @Test
    void rejectsInvalidCsvInputsAtomically() {
        TransactionRepository repo = new TransactionRepository();
        CsvImportUseCase useCase = new CsvImportUseCase(repo, FIXED_CLOCK);

        assertThrows(ValidationException.class, () -> useCase.importCsv(0, "2026-12-01,A,B,INCOME,100"));
        assertThrows(ValidationException.class, () -> useCase.importCsv(1, null));
        assertThrows(ValidationException.class, () -> useCase.importCsv(1, "   "));
        assertThrows(ValidationException.class, () -> useCase.importCsv(1, "tanggal,deskripsi,kategori,tipe,nominal"));
        assertThrows(ValidationException.class, () -> useCase.importCsv(1, "2026-12-01,A,B,INCOME"));
        assertThrows(ValidationException.class, () -> useCase.importCsv(1, "bad-date,A,B,INCOME,100"));
        assertThrows(ValidationException.class, () -> useCase.importCsv(1, "2026-12-01,   ,B,INCOME,100"));
        assertThrows(ValidationException.class, () -> useCase.importCsv(1, "2026-12-01,A,B,UNKNOWN,100"));
        assertThrows(ValidationException.class, () -> useCase.importCsv(1, "2026-12-01,A,B,INCOME,abc"));
        assertThrows(ValidationException.class, () -> useCase.importCsv(1, "2026-12-01,A,B,INCOME,0"));

        String tooManyRows = "2026-12-01,Item,Bisnis,INCOME,1000\n".repeat(CsvImportUseCase.MAX_IMPORT_ROWS + 1);
        assertThrows(ValidationException.class, () -> useCase.importCsv(1, tooManyRows));
        assertThrows(ValidationException.class, () -> useCase.loadSampleBusinessDataset(0));

        assertEquals(0, repo.findByUserId(1).size());
    }
}
