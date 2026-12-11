package com.example.english_app;

import com.google.gson.JsonParser;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class WritingFeedbackMapperTest {
    @Test
    public void mapsThreeAnswersToFeedbackByPromptAndVersionRegardlessOfOrder() {
        String json = "{\"jobs\":[{\"job_id\":\"job-1\",\"job_kind\":\"initial\","
            + "\"prompt_id\":null,\"version\":1,\"generation\":1,\"status\":\"ready\","
            + "\"feedback\":["
            + "{\"prompt_id\":\"p2\",\"version\":1,\"grammar_feedback\":\"grammar 2\"},"
            + "{\"prompt_id\":\"p3\",\"version\":1,\"grammar_feedback\":\"grammar 3\"},"
            + "{\"prompt_id\":\"p1\",\"version\":1,\"grammar_feedback\":\"grammar 1\"}]}],"
            + "\"writing_versions\":["
            + "{\"prompt_id\":\"p3\",\"version\":1,\"text\":\"answer 3\"},"
            + "{\"prompt_id\":\"p1\",\"version\":1,\"text\":\"answer 1\"},"
            + "{\"prompt_id\":\"p2\",\"version\":1,\"text\":\"answer 2\"}]}";

        List<WritingFeedbackMapper.Entry> entries = WritingFeedbackMapper.map(
            JsonParser.parseString(json).getAsJsonObject());

        assertEquals(3, entries.size());
        assertEquals("answer 3", entries.get(0).text);
        assertEquals("grammar 3", entries.get(0).feedback.get("grammar_feedback").getAsString());
        assertEquals("answer 1", entries.get(1).text);
        assertEquals("grammar 1", entries.get(1).feedback.get("grammar_feedback").getAsString());
        assertEquals("answer 2", entries.get(2).text);
        assertEquals("grammar 2", entries.get(2).feedback.get("grammar_feedback").getAsString());
    }

    @Test
    public void keepsAllOriginalAnswersWhenInitialJobIsStillProcessing() {
        String json = "{\"jobs\":[{\"job_id\":\"job-pending\",\"job_kind\":\"initial\","
            + "\"prompt_id\":null,\"version\":1,\"status\":\"processing\",\"feedback\":null}],"
            + "\"writing_versions\":["
            + "{\"prompt_id\":\"p1\",\"version\":1,\"text\":\"first answer\"},"
            + "{\"prompt_id\":\"p2\",\"version\":1,\"text\":\"second answer\"},"
            + "{\"prompt_id\":\"p3\",\"version\":1,\"text\":\"third answer\"}]}";

        List<WritingFeedbackMapper.Entry> entries = WritingFeedbackMapper.map(
            JsonParser.parseString(json).getAsJsonObject());

        assertEquals(3, entries.size());
        for (WritingFeedbackMapper.Entry entry : entries) {
            assertEquals("processing", entry.status);
            assertNull(entry.feedback);
            assertFalse(entry.canRetry);
        }
    }

    @Test
    public void onlyFailedJobCanBeRetriedAndRetainsBackendJobId() {
        String failed = "{\"jobs\":[{\"job_id\":\"failed-job-id\",\"job_kind\":\"initial\","
            + "\"prompt_id\":null,\"version\":1,\"status\":\"failed\"}],"
            + "\"writing_versions\":[{\"prompt_id\":\"p1\",\"version\":1,\"text\":\"answer text\"}]}";
        String retryable = failed.replace("failed-job-id", "retryable-job-id")
            .replace("\"status\":\"failed\"", "\"status\":\"retryable_error\"");

        WritingFeedbackMapper.Entry failedEntry = WritingFeedbackMapper.map(
            JsonParser.parseString(failed).getAsJsonObject()).get(0);
        WritingFeedbackMapper.Entry retryableEntry = WritingFeedbackMapper.map(
            JsonParser.parseString(retryable).getAsJsonObject()).get(0);

        assertTrue(failedEntry.canRetry);
        assertEquals("failed-job-id", failedEntry.jobId);
        assertFalse(retryableEntry.canRetry);
    }
}
