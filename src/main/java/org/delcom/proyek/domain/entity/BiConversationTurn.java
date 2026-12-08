package org.delcom.proyek.domain.entity;

/**
 * Prior conversational turn passed to the planner for follow-up context without exposing raw transaction data.
 *
 * @param question prior user question
 * @param plan     structured plan produced for that question
 */
public record BiConversationTurn(String question, QueryPlan plan) {
}
