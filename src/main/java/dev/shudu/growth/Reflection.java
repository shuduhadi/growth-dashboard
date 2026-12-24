package dev.shudu.growth;

import java.util.Map;

// One month looked back on. scores maps a pillar id to 1-5.
public record Reflection(String proud, String challenged, String learned, String focus,
                         Map<Integer, Integer> scores) {
}
