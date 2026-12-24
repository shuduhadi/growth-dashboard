package dev.shudu.growth;

import java.util.List;

public record Year(int year, String title, String principle, String vision, String mission, String letter,
                   List<Quarter> quarters) {
}
