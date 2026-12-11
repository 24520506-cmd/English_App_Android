package com.example.english_app;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Builds the two distinct summaries shown after a learner submits writing. */
public final class LessonCompleteSummaryMapper {
    private LessonCompleteSummaryMapper() { }

    public static final class Summary {
        public final String writingTitle;
        public final String writingBody;
        public final String vocabularyTitle;
        public final String vocabularyBody;
        public final int vocabularyCount;
        public final int answerCount;

        private Summary(String writingTitle, String writingBody, String vocabularyTitle,
                        String vocabularyBody, int vocabularyCount, int answerCount) {
            this.writingTitle = writingTitle;
            this.writingBody = writingBody;
            this.vocabularyTitle = vocabularyTitle;
            this.vocabularyBody = vocabularyBody;
            this.vocabularyCount = vocabularyCount;
            this.answerCount = answerCount;
        }
    }

    public static Summary from(JsonObject lesson, JsonObject submission) {
        StringBuilder writing = new StringBuilder();
        int answerCount = 0;
        JsonArray answers = array(submission, "answers");
        for (JsonElement item : answers) {
            if (item == null || !item.isJsonObject()) continue;
            JsonObject answer = item.getAsJsonObject();
            String sentence = string(answer, "text");
            if (sentence.isEmpty()) continue;
            if (writing.length() > 0) writing.append("\n\n");
            writing.append(sentence);
            JsonArray missing = array(answer, "missing_target");
            if (!missing.isEmpty()) {
                writing.append("\nTừ mục tiêu cần bổ sung: ");
                for (int i = 0; i < missing.size(); i++) {
                    if (i > 0) writing.append(", ");
                    writing.append(missing.get(i).isJsonPrimitive()
                        ? missing.get(i).getAsString() : missing.get(i).toString());
                }
            }
            answerCount++;
        }

        JsonArray vocabulary = array(lesson, "vocabulary");
        StringBuilder words = new StringBuilder();
        for (JsonElement item : vocabulary) {
            if (item == null || !item.isJsonObject()) continue;
            String headword = string(item.getAsJsonObject(), "headword");
            if (headword.isEmpty()) continue;
            if (words.length() > 0) words.append('\n');
            words.append("✓ ").append(headword);
        }
        return new Summary("CÂU VIẾT ĐÃ NỘP · " + answerCount, writing.toString(),
            "TỪ VỰNG ĐÃ HỌC · " + vocabulary.size(), words.toString(),
            vocabulary.size(), answerCount);
    }

    private static JsonArray array(JsonObject object, String key) {
        JsonElement value = object == null ? null : object.get(key);
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object == null ? null : object.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString().trim();
    }
}
