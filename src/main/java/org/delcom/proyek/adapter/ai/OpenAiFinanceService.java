package org.delcom.proyek.adapter.ai;

import org.delcom.proyek.domain.entity.AiGeneratedTransaction;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.exception.DomainException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.IFinanceAiService;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * OpenAI-compatible HTTP client adapter that extracts structured cashflow transactions from prompts.
 */
public class OpenAiFinanceService implements IFinanceAiService {

    private static final String SYSTEM_PROMPT = """
            Anda adalah asisten pencatat keuangan pribadi (Cashflow).
            Ekstrak catatan transaksi dari teks pengguna menjadi JSON array murni tanpa penjelasan tambahan.
            Setiap objek wajib memiliki field:
            - "description": string keterangan singkat transaksi
            - "amount": integer nominal Rupiah positif (tanpa simbol mata uang atau pemisah ribuan)
            - "type": "INCOME" (untuk pemasukan) atau "EXPENSE" (untuk pengeluaran)
            - "category": salah satu dari ["Makanan", "Transport", "Tagihan", "Belanja", "Kesehatan", "Hiburan", "Pendidikan", "Gaji", "Bisnis", "Lainnya", "Tanpa kategori"]
            Contoh output: [{"description":"Gaji","amount":5000000,"type":"INCOME","category":"Gaji"}]
            """;

    private final String endpoint;
    private final String apiKey;
    private final String model;
    private final HttpClient httpClient;
    private final JsonMapper jsonMapper;

    public OpenAiFinanceService(String endpoint, String apiKey, String model) {
        this(endpoint, apiKey, model, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build());
    }

    public OpenAiFinanceService(String endpoint, String apiKey, String model, HttpClient httpClient) {
        this.endpoint = endpoint == null ? "" : endpoint.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null ? "" : model.trim();
        this.httpClient = httpClient;
        this.jsonMapper = JsonMapper.builder().build();
    }

    @Override
    public List<AiGeneratedTransaction> generateTransactions(String prompt) throws DomainException {
        if (prompt == null || prompt.isBlank()) {
            throw new ValidationException("Prompt AI tidak boleh kosong.");
        }
        if (endpoint.isEmpty() || apiKey.isEmpty() || model.isEmpty()) {
            throw new DomainException("Konfigurasi OPENAI_ENDPOINT, OPENAI_KEY, atau OPENAI_MODEL belum lengkap.");
        }

        String requestBody = buildRequestBody(prompt.trim());
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(resolveCompletionsUrl(endpoint)))
                .timeout(Duration.ofSeconds(45))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();

        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new DomainException("Permintaan AI terinterupsi.", ex);
        } catch (IOException ex) {
            throw new DomainException("Gagal menghubungi layanan AI: " + ex.getMessage(), ex);
        }

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new DomainException("Layanan AI mengembalikan status HTTP " + response.statusCode());
        }

        return parseResponse(response.body());
    }

    private String buildRequestBody(String prompt) {
        ObjectNode root = jsonMapper.createObjectNode();
        root.put("model", model);
        root.put("temperature", 0.2);

        ArrayNode messages = root.putArray("messages");
        ObjectNode systemMsg = messages.addObject();
        systemMsg.put("role", "system");
        systemMsg.put("content", SYSTEM_PROMPT);

        ObjectNode userMsg = messages.addObject();
        userMsg.put("role", "user");
        userMsg.put("content", prompt);
        return jsonMapper.writeValueAsString(root);
    }

    private List<AiGeneratedTransaction> parseResponse(String responseBody) throws DomainException {
        try {
            JsonNode envelope = jsonMapper.readTree(responseBody);
            String content = envelope.path("choices").path(0).path("message").path("content").asString("");
            String jsonArrayText = extractJsonArray(content);
            JsonNode arrayNode = jsonMapper.readTree(jsonArrayText);
            if (arrayNode.isEmpty()) {
                throw new DomainException("Respons AI tidak menghasilkan daftar transaksi.");
            }
            List<AiGeneratedTransaction> items = new ArrayList<>();
            for (JsonNode itemNode : arrayNode) {
                items.add(toGeneratedTransaction(itemNode));
            }
            return items;
        } catch (JacksonException ex) {
            throw new DomainException("Gagal mem-parsing respons JSON dari AI.", ex);
        }
    }

    private AiGeneratedTransaction toGeneratedTransaction(JsonNode node) throws DomainException {
        String description = node.path("description").asString("").trim();
        if (description.isEmpty()) {
            throw new DomainException("Item transaksi dari AI memiliki keterangan kosong.");
        }
        long amount = node.path("amount").asLong(0L);
        if (amount <= 0) {
            throw new DomainException("Item transaksi dari AI memiliki jumlah tidak valid: " + amount);
        }
        TransactionType type = parseType(node.path("type").asString(""));
        String category = node.path("category").asString("");
        return new AiGeneratedTransaction(description, amount, type, category);
    }

    private static TransactionType parseType(String rawType) throws DomainException {
        String normalized = rawType.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "INCOME", "PEMASUKAN" -> TransactionType.INCOME;
            case "EXPENSE", "PENGELUARAN" -> TransactionType.EXPENSE;
            default -> throw new DomainException("Tipe transaksi AI tidak dikenali: " + rawType);
        };
    }

    static String resolveCompletionsUrl(String baseUrl) {
        String cleaned = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        if (cleaned.endsWith("/chat/completions")) {
            return cleaned;
        }
        return cleaned + "/chat/completions";
    }

    static String extractJsonArray(String content) throws DomainException {
        int start = content.indexOf('[');
        int end = content.lastIndexOf(']');
        if (start < 0 || end < start) {
            throw new DomainException("Respons AI tidak memuat format JSON array yang valid.");
        }
        return content.substring(start, end + 1);
    }
}
