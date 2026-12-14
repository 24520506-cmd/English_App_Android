package com.example.english_app;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** Maps a writing version to its feedback item by prompt_id and version. */
public final class WritingFeedbackMapper {
    private WritingFeedbackMapper() { }

    public static final class Entry {
        public final String promptId;
        public final int version;
        public final String text;
        public final String status;
        public final String jobId;
        public final String jobKind;
        public final String retryAfterAt;
        public final JsonObject feedback;
        public final boolean canRetry;

        private Entry(String promptId, int version, String text, String status, String jobId,
                      String jobKind, String retryAfterAt, JsonObject feedback, boolean canRetry) {
            this.promptId = promptId;
            this.version = version;
            this.text = text;
            this.status = status;
            this.jobId = jobId;
            this.jobKind = jobKind;
            this.retryAfterAt = retryAfterAt;
            this.feedback = feedback;
            this.canRetry = canRetry;
        }
    }

    public static List<Entry> map(JsonObject response) {
        JsonArray jobs = array(response, "jobs");
        JsonArray versions = array(response, "writing_versions");
        List<Entry> result = new ArrayList<>();
        for (JsonElement versionValue : versions) {
            if (versionValue == null || !versionValue.isJsonObject()) continue;
            JsonObject writing = versionValue.getAsJsonObject();
            String promptId = string(writing, "prompt_id");
            if (promptId.isEmpty()) continue;
            int version = number(writing, "version");
            JsonObject matchedJob = null;
            JsonObject matchedFeedback = null;

            for (JsonElement jobValue : jobs) {
                if (jobValue == null || !jobValue.isJsonObject()) continue;
                JsonObject job = jobValue.getAsJsonObject();
                JsonArray feedbackItems = array(job, "feedback");
                for (JsonElement feedbackValue : feedbackItems) {
                    if (feedbackValue == null || !feedbackValue.isJsonObject()) continue;
                    JsonObject feedback = feedbackValue.getAsJsonObject();
                    if (promptId.equals(string(feedback, "prompt_id"))
                            && version == number(feedback, "version")) {
                        matchedJob = job;
                        matchedFeedback = feedback;
                        break;
                    }
                }
                if (matchedFeedback != null) break;
            }

            if (matchedJob == null) {
                matchedJob = findApplicableJob(jobs, promptId, version);
            }
            String state = matchedJob == null ? "missing_feedback" : string(matchedJob, "status");
            if (matchedFeedback == null && "ready".equals(state)) state = "missing_feedback";
            if ("ready".equals(state) && !hasCompleteFeedback(matchedFeedback)) state = "missing_feedback";
            String jobId = matchedJob == null ? "" : string(matchedJob, "job_id");
            String jobKind = matchedJob == null ? "" : string(matchedJob, "job_kind");
            result.add(new Entry(promptId, version, string(writing, "text"), state, jobId,
                jobKind, matchedJob == null ? "" : string(matchedJob, "retry_after_at"),
                matchedFeedback, "failed".equals(state) && !jobId.isEmpty()));
        }
        return result;
    }

    private static boolean hasCompleteFeedback(JsonObject feedback) {
        if (feedback == null) return false;
        for (String key : new String[]{"grammar_feedback", "usage_feedback", "naturalness_feedback",
                "suggested_sentence"}) {
            if (string(feedback, key).trim().isEmpty()) return false;
        }
        return true;
    }

    private static JsonObject findApplicableJob(JsonArray jobs, String promptId, int version) {
        JsonObject best = null;
        for (JsonElement jobValue : jobs) {
            if (jobValue == null || !jobValue.isJsonObject()) continue;
            JsonObject job = jobValue.getAsJsonObject();
            if (number(job, "version") != version) continue;
            String kind = string(job, "job_kind");
            String jobPrompt = string(job, "prompt_id");
            boolean applies = "initial".equals(kind) && jobPrompt.isEmpty() && version == 1
                || !jobPrompt.isEmpty() && promptId.equals(jobPrompt);
            if (!applies) continue;
            if (best == null || number(job, "generation") >= number(best, "generation")) best = job;
        }
        return best;
    }

    private static JsonArray array(JsonObject object, String key) {
        JsonElement value = object == null ? null : object.get(key);
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object == null ? null : object.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }

    private static int number(JsonObject object, String key) {
        try {
            JsonElement value = object == null ? null : object.get(key);
            return value == null || value.isJsonNull() ? 0 : value.getAsInt();
        } catch (RuntimeException invalid) {
            return 0;
        }
    }
}
