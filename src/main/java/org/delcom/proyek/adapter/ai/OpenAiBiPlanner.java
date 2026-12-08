package org.delcom.proyek.adapter.ai;

import org.delcom.proyek.domain.entity.BiConversationTurn;
import org.delcom.proyek.domain.entity.BiPlanContext;
import org.delcom.proyek.domain.entity.BiPlanResponse;
import org.delcom.proyek.domain.entity.QueryPlan;
import org.delcom.proyek.domain.exception.DomainException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.IBiPlannerService;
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

/**
 * OpenAI-compatible NL-BI planner that translates natural-language questions into structured {@link QueryPlan} JSON.
 * Never sends user IDs, transaction descriptions, or monetary amounts to the LLM provider.
 */
public class OpenAiBiPlanner implements IBiPlannerService {

    private final String endpoint;
    private final String apiKey;
    private final String model;
    private final HttpClient httpClient;
    private final JsonMapper jsonMapper;

    public OpenAiBiPlanner(String endpoint, String apiKey, String model) {
        this(endpoint, apiKey, model, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
    }

    public OpenAiBiPlanner(String endpoint, String apiKey, String model, HttpClient httpClient) {
        this.endpoint = endpoint == null ? "" : endpoint.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null ? "" : model.trim();
        this.httpClient = httpClient;
        this.jsonMapper = JsonMapper.builder().build();
    }

    @Override
    public BiPlanResponse planQuestion(BiPlanContext context) throws DomainException {
        if (context == null || context.question() == null || context.question().isBlank()) {
            throw new ValidationException("Pertanyaan tidak boleh kosong.");
        }
        if (endpoint.isEmpty() || apiKey.isEmpty() || model.isEmpty()) {
            throw new DomainException("Konfigurasi OPENAI_ENDPOINT, OPENAI_KEY, atau OPENAI_MODEL belum lengkap.");
        }

        String requestBody = buildRequestBody(context);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(OpenAiFinanceService.resolveCompletionsUrl(endpoint)))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();

        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new DomainException("Permintaan perencana NL-BI terinterupsi.", ex);
        } catch (IOException ex) {
            throw new DomainException("Gagal menghubungi layanan AI NL-BI: " + ex.getMessage(), ex);
        }

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new DomainException("Layanan AI NL-BI mengembalikan status HTTP " + response.statusCode());
        }

        String content = extractMessageContent(response.body());
        String jsonObject = extractJsonObject(content);
        QueryPlan plan = QueryPlanJsonCodec.parse(jsonObject);
        return new BiPlanResponse(plan, QueryPlanJsonCodec.toJson(plan), model);
    }

    private String buildRequestBody(BiPlanContext context) {
        ObjectNode root = jsonMapper.createObjectNode();
        root.put("model", model);
        root.put("temperature", 0.1);

        ArrayNode messages = root.putArray("messages");
        ObjectNode systemMsg = messages.addObject();
        systemMsg.put("role", "system");
        systemMsg.put("content", buildSystemPrompt(context));

        for (BiConversationTurn turn : context.conversationHistory()) {
            ObjectNode prevUser = messages.addObject();
            prevUser.put("role", "user");
            prevUser.put("content", turn.question());

            ObjectNode prevAssistant = messages.addObject();
            prevAssistant.put("role", "assistant");
            prevAssistant.put("content", QueryPlanJsonCodec.toJson(turn.plan()));
        }

        ObjectNode userMsg = messages.addObject();
        userMsg.put("role", "user");
        userMsg.put("content", context.question().trim());
        return jsonMapper.writeValueAsString(root);
    }

    private String buildSystemPrompt(BiPlanContext context) {
        String categories = context.availableCategories().isEmpty()
                ? "Tanpa kategori"
                : String.join(", ", context.availableCategories());
        return """
                Anda adalah perencana kueri Business Intelligence untuk aplikasi Cashflow.
                Tugas Anda HANYA mengembalikan satu objek JSON QueryPlan murni (tanpa SQL, tanpa angka hasil, tanpa markdown).
                Tanggal hari ini: %s (zona waktu %s).
                Daftar kategori tersedia: [%s].
                Skema JSON wajib:
                {
                  "intent": "aggregate" | "compare_periods" | "top_n" | "trend" | "clarify" | "out_of_scope",
                  "metric": "sum" | "avg" | "count" | "min" | "max",
                  "filters": { "type": "INCOME" | "EXPENSE" | null, "category": string | null },
                  "periods": [ { "label": string, "from": "YYYY-MM-DD", "to": "YYYY-MM-DD" } ],
                  "group_by": "none" | "category" | "day" | "month" | "type",
                  "limit": integer | null,
                  "chart": "number" | "table" | "bar" | "line",
                  "clarification_message": string | null,
                  "suggested_interpretations": [ string ]
                }
                Aturan ketat:
                - Jangan pernah menyertakan user_id atau SQL.
                - Jika pengguna meminta ubah/hapus/tambah data, data pengguna lain, atau hal di luar transaksi pribadi, gunakan intent "out_of_scope".
                - Jika pertanyaan terlalu ambigu, gunakan intent "clarify" dengan 2-3 suggested_interpretations.
                - Untuk "compare_periods", berikan tepat 2 periode berurutan.
                - Untuk "top_n", berikan 1 periode, limit 1..50, dan chart "table".
                - Untuk "trend", berikan 1 periode, group_by "day" atau "month", dan chart "line".
                """.formatted(context.today(), context.zoneId().getId(), categories);
    }

    private String extractMessageContent(String responseBody) throws DomainException {
        try {
            JsonNode envelope = jsonMapper.readTree(responseBody);
            return envelope.path("choices").path(0).path("message").path("content").asString("");
        } catch (JacksonException ex) {
            throw new DomainException("Gagal membaca respons JSON layanan AI NL-BI.", ex);
        }
    }

    static String extractJsonObject(String content) throws DomainException {
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        if (start < 0 || end < start) {
            throw new DomainException("Respons AI NL-BI tidak memuat objek JSON yang valid.");
        }
        return content.substring(start, end + 1);
    }
}
