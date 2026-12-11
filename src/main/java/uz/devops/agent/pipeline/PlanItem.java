package uz.devops.agent.pipeline;

import java.time.Instant;

/** Rejadagi mavzu: {@code publishAt} kelganda generatsiya qilinib review'ga yuboriladi. */
public record PlanItem(Instant publishAt, String topic) {
}
