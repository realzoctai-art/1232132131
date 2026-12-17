package com.matchrecorder;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

public final class Analysis {
    public enum Sev { BAD, WARN, GOOD, INFO }

    /** A practice routine the built-in coach suggests for a mistake. */
    public record Drill(String topic, int minutes, String text) {}

    public record Insight(Sev sev, String title, String tip, Drill drill) {
        public Insight(Sev sev, String title, String tip) { this(sev, title, tip, null); }
    }

    public int score;
    public String grade = "C";
    public final LinkedHashMap<String, Integer> scores = new LinkedHashMap<>();
    public final List<Insight> insights = new ArrayList<>();
}
