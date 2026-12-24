package dev.shudu.growth;

// A request to start a year. from is the year to copy, or null for an empty one.
public record NewYear(Integer year, Integer from, boolean words, boolean areas, boolean goals,
                      boolean schedule, boolean habits, boolean categories) {
}
