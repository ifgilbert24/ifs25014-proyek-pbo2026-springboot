package org.delcom.proyek;

import com.sun.net.httpserver.HttpServer;
import org.delcom.proyek.adapter.ai.InMemoryFinanceAiService;
import org.delcom.proyek.adapter.ai.OpenAiFinanceService;
import org.delcom.proyek.domain.entity.AiGeneratedTransaction;
import org.delcom.proyek.domain.entity.TransactionCategories;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.exception.DomainException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FinanceAiServiceTest {

    @Test
    void inMemoryAiStubCoversPromptVariants() throws DomainException {
        InMemoryFinanceAiService stub = new InMemoryFinanceAiService();
        assertThrows(ValidationException.class, () -> stub.generateTransactions(null));
        assertThrows(ValidationException.class, () -> stub.generateTransactions("  "));
        List<AiGeneratedTransaction> gajiItems = stub.generateTransactions("Gaji bulan ini");
        assertEquals(2, gajiItems.size());
        assertEquals("Gaji", gajiItems.get(0).category());
        assertEquals("Belanja", gajiItems.get(1).category());
        List<AiGeneratedTransaction> otherItems = stub.generateTransactions("Beli pulsa");
        assertEquals(1, otherItems.size());
        assertEquals(TransactionCategories.DEFAULT_CATEGORY, otherItems.getFirst().category());
    }

    @Test
    void openAiServiceParsesMockHttpServerResponsesAndHandlesErrors() throws Exception {
        AtomicInteger statusToReturn = new AtomicInteger(200);
        AtomicReference<String> bodyToReturn = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            byte[] bytes = bodyToReturn.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(statusToReturn.get(), bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        try {
            String baseUrl = "http://localhost:" + server.getAddress().getPort() + "/v1";
            OpenAiFinanceService service = new OpenAiFinanceService(baseUrl, "test-key", "gpt-4o-mini");

            bodyToReturn.set("""
                    {"choices":[{"message":{"content":"```json\\n[{\\"description\\":\\"Bonus\\",\\"amount\\":1000000,\\"type\\":\\"PEMASUKAN\\",\\"category\\":\\"Gaji\\"},{\\"description\\":\\"Makan\\",\\"amount\\":25000,\\"type\\":\\"PENGELUARAN\\"}]\\n```"}}]}
                    """);
            List<AiGeneratedTransaction> parsed = service.generateTransactions("Bonus dan makan");
            assertEquals(2, parsed.size());
            assertEquals(TransactionType.INCOME, parsed.get(0).type());
            assertEquals("Gaji", parsed.get(0).category());
            assertEquals(TransactionType.EXPENSE, parsed.get(1).type());
            assertEquals(TransactionCategories.DEFAULT_CATEGORY, parsed.get(1).category());

            OpenAiFinanceService trailingSlashAndDirectUrl = new OpenAiFinanceService(
                    baseUrl + "/chat/completions",
                    "key",
                    "model"
            );
            bodyToReturn.set("""
                    {"choices":[{"message":{"content":"[{\\"description\\":\\"Kopi\\",\\"amount\\":15000,\\"type\\":\\"EXPENSE\\",\\"category\\":\\"Makanan\\"}]"}}]}
                    """);
            assertEquals(1, trailingSlashAndDirectUrl.generateTransactions("Kopi").size());

            OpenAiFinanceService slashBase = new OpenAiFinanceService(baseUrl + "/", "key", "model");
            assertEquals(1, slashBase.generateTransactions("Kopi").size());

            bodyToReturn.set("""
                    {"choices":[{"message":{"content":"[]"}}]}
                    """);
            assertThrows(DomainException.class, () -> service.generateTransactions("kosong"));

            bodyToReturn.set("""
                    {"choices":[{"message":{"content":"[{\\"description\\":\\"\\",\\"amount\\":100,\\"type\\":\\"INCOME\\"}]"}}]}
                    """);
            assertThrows(DomainException.class, () -> service.generateTransactions("bad desc"));

            bodyToReturn.set("""
                    {"choices":[{"message":{"content":"[{\\"description\\":\\"Test\\",\\"amount\\":0,\\"type\\":\\"INCOME\\"}]"}}]}
                    """);
            assertThrows(DomainException.class, () -> service.generateTransactions("bad amount"));

            bodyToReturn.set("""
                    {"choices":[{"message":{"content":"[{\\"description\\":\\"Test\\",\\"amount\\":100,\\"type\\":\\"OTHER\\"}]"}}]}
                    """);
            assertThrows(DomainException.class, () -> service.generateTransactions("bad type"));

            bodyToReturn.set("""
                    {"choices":[{"message":{"content":"tanpa kurung siku"}}]}
                    """);
            assertThrows(DomainException.class, () -> service.generateTransactions("no brackets"));

            bodyToReturn.set("""
                    {"choices":[{"message":{"content":"] terbalik ["}}]}
                    """);
            assertThrows(DomainException.class, () -> service.generateTransactions("reversed brackets"));

            bodyToReturn.set("""
                    {"choices":[{"message":{"content":"[invalid json]"}}]}
                    """);
            assertThrows(DomainException.class, () -> service.generateTransactions("invalid json"));

            statusToReturn.set(500);
            bodyToReturn.set("error");
            assertThrows(DomainException.class, () -> service.generateTransactions("server error"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void validatesConfigAndHandlesClientExceptions() throws Exception {
        OpenAiFinanceService missingAll = new OpenAiFinanceService(null, null, null);
        assertThrows(ValidationException.class, () -> missingAll.generateTransactions(null));
        assertThrows(ValidationException.class, () -> missingAll.generateTransactions("  "));
        assertThrows(DomainException.class, () -> missingAll.generateTransactions("prompt"));
        assertThrows(DomainException.class, () ->
                new OpenAiFinanceService("http://localhost", "", "m").generateTransactions("prompt"));
        assertThrows(DomainException.class, () ->
                new OpenAiFinanceService("http://localhost", "k", "").generateTransactions("prompt"));

        HttpClient ioClient = mock(HttpClient.class);
        when(ioClient.send(any(HttpRequest.class), any())).thenThrow(new IOException("network down"));
        OpenAiFinanceService ioService = new OpenAiFinanceService("http://localhost", "k", "m", ioClient);
        assertThrows(DomainException.class, () -> ioService.generateTransactions("prompt"));

        HttpClient interruptedClient = mock(HttpClient.class);
        when(interruptedClient.send(any(HttpRequest.class), any())).thenThrow(new InterruptedException("interrupted"));
        OpenAiFinanceService interruptedService =
                new OpenAiFinanceService("http://localhost", "k", "m", interruptedClient);
        assertThrows(DomainException.class, () -> interruptedService.generateTransactions("prompt"));
        assertTrue(Thread.interrupted());

        @SuppressWarnings("unchecked")
        HttpResponse<Object> lowStatusResp = mock(HttpResponse.class);
        when(lowStatusResp.statusCode()).thenReturn(199);
        HttpClient lowStatusClient = mock(HttpClient.class);
        when(lowStatusClient.send(any(HttpRequest.class), any())).thenReturn(lowStatusResp);
        OpenAiFinanceService lowStatusService =
                new OpenAiFinanceService("http://localhost", "k", "m", lowStatusClient);
        assertThrows(DomainException.class, () -> lowStatusService.generateTransactions("prompt"));
    }
}
