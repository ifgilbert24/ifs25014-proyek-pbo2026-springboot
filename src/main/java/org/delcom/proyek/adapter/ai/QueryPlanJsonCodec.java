package org.delcom.proyek.adapter.ai;

import org.delcom.proyek.domain.entity.ChartType;
import org.delcom.proyek.domain.entity.DatePeriod;
import org.delcom.proyek.domain.entity.GroupBy;
import org.delcom.proyek.domain.entity.QueryFilters;
import org.delcom.proyek.domain.entity.QueryIntent;
import org.delcom.proyek.domain.entity.QueryMetric;
import org.delcom.proyek.domain.entity.QueryPlan;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.exception.DomainException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Serializes and parses structured {@link QueryPlan} JSON payloads while stripping any model-supplied user_id.
 */
public final class QueryPlanJsonCodec {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    private QueryPlanJsonCodec() {
    }

    /**
     * Parses raw JSON text into a {@link QueryPlan}. Any {@code user_id} property is intentionally ignored.
     *
     * @param json JSON string representing a query plan
     * @return parsed query plan
     * @throws DomainException if JSON or field formats are invalid
     */
    public static QueryPlan parse(String json) throws DomainException {
        if (json == null || json.isBlank()) {
            throw new DomainException("Rencana kueri JSON tidak boleh kosong.");
        }
        try {
            JsonNode root = JSON_MAPPER.readTree(json);
            if (!root.isObject()) {
                throw new DomainException("Rencana kueri harus berupa objek JSON.");
            }
            QueryIntent intent = QueryIntent.fromWire(root.path("intent").asString(""));
            String rawMetric = root.path("metric").asString("");
            QueryMetric metric = rawMetric.isBlank()
                    ? QueryMetric.SUM
                    : QueryMetric.fromWire(rawMetric);

            QueryFilters filters = parseFilters(root.path("filters"));
            List<DatePeriod> periods = parsePeriods(root.path("periods"));
            GroupBy groupBy = GroupBy.fromWire(root.path("group_by").asString(""));
            Integer limit = root.hasNonNull("limit") ? root.get("limit").asInt() : null;
            ChartType chart = ChartType.fromWire(root.path("chart").asString(""));
            String clarificationMessage = root.hasNonNull("clarification_message")
                    ? root.get("clarification_message").asString("")
                    : null;
            List<String> suggestions = parseSuggestions(root.path("suggested_interpretations"));

            return new QueryPlan(
                    intent,
                    metric,
                    filters,
                    periods,
                    groupBy,
                    limit,
                    chart,
                    clarificationMessage,
                    suggestions
            );
        } catch (JacksonException | IllegalArgumentException | DateTimeParseException ex) {
            throw new DomainException("Gagal mem-parsing rencana kueri: " + ex.getMessage(), ex);
        }
    }

    /**
     * Serializes a {@link QueryPlan} to canonical JSON without any {@code user_id}.
     *
     * @param plan structured query plan
     * @return canonical JSON representation
     */
    public static String toJson(QueryPlan plan) {
        ObjectNode root = JSON_MAPPER.createObjectNode();
        root.put("intent", plan.intent().wireValue());
        root.put("metric", plan.metric().wireValue());

        ObjectNode filtersNode = root.putObject("filters");
        if (plan.filters().type() != null) {
            filtersNode.put("type", plan.filters().type().name());
        } else {
            filtersNode.putNull("type");
        }
        if (plan.filters().category() != null) {
            filtersNode.put("category", plan.filters().category());
        } else {
            filtersNode.putNull("category");
        }

        ArrayNode periodsNode = root.putArray("periods");
        for (DatePeriod period : plan.periods()) {
            ObjectNode periodNode = periodsNode.addObject();
            periodNode.put("label", period.label());
            periodNode.put("from", period.from().toString());
            periodNode.put("to", period.to().toString());
        }

        root.put("group_by", plan.groupBy().wireValue());
        if (plan.limit() != null) {
            root.put("limit", plan.limit());
        } else {
            root.putNull("limit");
        }
        root.put("chart", plan.chart().wireValue());

        if (plan.clarificationMessage() != null) {
            root.put("clarification_message", plan.clarificationMessage());
        } else {
            root.putNull("clarification_message");
        }

        ArrayNode suggestionsNode = root.putArray("suggested_interpretations");
        for (String suggestion : plan.suggestedInterpretations()) {
            suggestionsNode.add(suggestion);
        }
        return JSON_MAPPER.writeValueAsString(root);
    }

    private static QueryFilters parseFilters(JsonNode filtersNode) {
        if (!filtersNode.isObject()) {
            return QueryFilters.NONE;
        }
        String rawType = filtersNode.hasNonNull("type") ? filtersNode.get("type").asString("") : "";
        TransactionType type = null;
        if (!rawType.isBlank()) {
            String normalized = rawType.trim().toUpperCase(Locale.ROOT);
            type = switch (normalized) {
                case "INCOME", "PEMASUKAN" -> TransactionType.INCOME;
                case "EXPENSE", "PENGELUARAN" -> TransactionType.EXPENSE;
                default -> throw new IllegalArgumentException("Filter tipe tidak dikenali: " + rawType);
            };
        }
        String category = filtersNode.hasNonNull("category") ? filtersNode.get("category").asString("") : null;
        return new QueryFilters(type, category);
    }

    private static List<DatePeriod> parsePeriods(JsonNode periodsNode) {
        if (!periodsNode.isArray()) {
            return List.of();
        }
        List<DatePeriod> periods = new ArrayList<>();
        for (JsonNode periodNode : periodsNode) {
            String label = periodNode.path("label").asString("").trim();
            LocalDate from = LocalDate.parse(periodNode.path("from").asString(""));
            LocalDate to = LocalDate.parse(periodNode.path("to").asString(""));
            periods.add(new DatePeriod(label.isEmpty() ? from + " s.d. " + to : label, from, to));
        }
        return periods;
    }

    private static List<String> parseSuggestions(JsonNode suggestionsNode) {
        if (!suggestionsNode.isArray()) {
            return List.of();
        }
        List<String> suggestions = new ArrayList<>();
        for (JsonNode node : suggestionsNode) {
            String text = node.asString("").trim();
            if (!text.isEmpty()) {
                suggestions.add(text);
            }
        }
        return suggestions;
    }
}
