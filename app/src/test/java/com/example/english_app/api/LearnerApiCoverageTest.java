package com.example.english_app.api;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.Gson;
import org.junit.Test;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.PUT;
import retrofit2.http.Path;

import static org.junit.Assert.assertEquals;

/** Contract checks for learner routes added from the current backend controllers. */
public class LearnerApiCoverageTest {
    @Test
    public void lessonProgressRoutesMatchBackendPaths() throws Exception {
        GET read = LearningApi.class.getMethod("lessonProgress", String.class, String.class)
                .getAnnotation(GET.class);
        PUT write = LearningApi.class.getMethod("setLessonStageProgress", String.class, String.class,
                String.class, LearningApi.StageProgressRequest.class).getAnnotation(PUT.class);

        assertEquals("me/lessons/{content_id}/progress", read.value());
        assertEquals("me/lessons/{content_id}/progress/{stage_id}", write.value());
        Path contentId = (Path) LearningApi.class.getMethod("lessonProgress", String.class, String.class)
                .getParameterAnnotations()[1][0];
        Path stageId = (Path) LearningApi.class.getMethod("setLessonStageProgress", String.class, String.class,
                String.class, LearningApi.StageProgressRequest.class).getParameterAnnotations()[2][0];
        assertEquals("content_id", contentId.value());
        assertEquals("stage_id", stageId.value());
    }

    @Test
    public void stageProgressRequestUsesCompletedField() {
        JsonObject actual = JsonParser.parseString(new Gson().toJson(
                new LearningApi.StageProgressRequest(true))).getAsJsonObject();

        assertEquals(JsonParser.parseString("{\"completed\":true}").getAsJsonObject(), actual);
    }

    @Test
    public void reminderDeviceRoutesMatchBackendPathsAndPayload() throws Exception {
        PUT register = ReviewApi.class.getMethod("registerReminderDevice", String.class,
                ReviewApi.ReminderDeviceRequest.class).getAnnotation(PUT.class);
        DELETE remove = ReviewApi.class.getMethod("removeReminderDevice", String.class, String.class)
                .getAnnotation(DELETE.class);

        assertEquals("me/review-reminders/devices", register.value());
        assertEquals("me/review-reminders/devices/{device_key}", remove.value());
        Path deviceKey = (Path) ReviewApi.class.getMethod("removeReminderDevice", String.class, String.class)
                .getParameterAnnotations()[1][0];
        assertEquals("device_key", deviceKey.value());
        JsonObject actual = JsonParser.parseString(new Gson().toJson(
                new ReviewApi.ReminderDeviceRequest("device-1", "push-token"))).getAsJsonObject();
        assertEquals(JsonParser.parseString("{\"device_key\":\"device-1\",\"push_token\":\"push-token\"}")
                .getAsJsonObject(), actual);
    }
}
