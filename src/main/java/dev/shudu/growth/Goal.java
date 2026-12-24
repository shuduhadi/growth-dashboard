package dev.shudu.growth;

public record Goal(int id, int pillarId, String area, Integer month, String title, boolean done, boolean dropped,
                   boolean carried) {
}