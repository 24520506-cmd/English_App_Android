package com.example.english_app.api;

import com.google.gson.JsonObject;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Query;

/** Authenticated endpoints for learner lesson progress, attempts, and submissions. */
public interface LearningApi {
    /** Legacy two-stage progress retained by the backend for compatibility. */
    @GET("me/lessons/{content_id}/progress")
    Call<JsonObject> lessonProgress(@Header("Authorization") String bearer,
            @Path("content_id") String contentId);

    /** Updates one of the backend's stage_1/stage_2 compatibility flags. */
    @PUT("me/lessons/{content_id}/progress/{stage_id}")
    Call<JsonObject> setLessonStageProgress(@Header("Authorization") String bearer,
            @Path("content_id") String contentId, @Path("stage_id") String stageId,
            @Body StageProgressRequest request);

    @POST("me/lessons/{content_id}/attempts")
    Call<JsonObject> startAttempt(@Header("Authorization") String bearer,
            @Path("content_id") String contentId, @Body JsonObject body);

    @GET("me/lessons/{content_id}/attempts/{attempt_id}")
    Call<JsonObject> attempt(@Header("Authorization") String bearer,
            @Path("content_id") String contentId, @Path("attempt_id") String attemptId);

    @PUT("me/lessons/{content_id}/attempts/{attempt_id}/vocabulary/{item_id}")
    Call<JsonObject> markVocabulary(@Header("Authorization") String bearer,
            @Path("content_id") String contentId, @Path("attempt_id") String attemptId,
            @Path("item_id") String itemId, @Body JsonObject body);

    @PUT("me/lessons/{content_id}/attempts/{attempt_id}/listening/drafts/{question_id}")
    Call<JsonObject> saveListeningDraft(@Header("Authorization") String bearer,
            @Path("content_id") String contentId, @Path("attempt_id") String attemptId,
            @Path("question_id") String questionId, @Body JsonObject body);

    @POST("me/lessons/{content_id}/attempts/{attempt_id}/listening/audio-completions")
    Call<JsonObject> completeAudio(@Header("Authorization") String bearer,
            @Path("content_id") String contentId, @Path("attempt_id") String attemptId,
            @Body JsonObject body);

    @POST("me/lessons/{content_id}/attempts/{attempt_id}/listening/submissions")
    Call<JsonObject> submitListening(@Header("Authorization") String bearer,
            @Path("content_id") String contentId, @Path("attempt_id") String attemptId,
            @Body JsonObject body);

    @PUT("me/lessons/{content_id}/attempts/{attempt_id}/writing/drafts/{prompt_id}")
    Call<JsonObject> saveWritingDraft(@Header("Authorization") String bearer,
            @Path("content_id") String contentId, @Path("attempt_id") String attemptId,
            @Path("prompt_id") String promptId, @Body JsonObject body);

    @POST("me/lessons/{content_id}/attempts/{attempt_id}/writing/submissions")
    Call<JsonObject> submitWriting(@Header("Authorization") String bearer,
            @Path("content_id") String contentId, @Path("attempt_id") String attemptId,
            @Body JsonObject body);

    @GET("me/learning/history")
    Call<JsonObject> history(@Header("Authorization") String bearer,
            @Query("page") int page, @Query("size") int size);

    @GET("me/learning/attempts/{attempt_id}/writing-feedback")
    Call<JsonObject> writingFeedback(@Header("Authorization") String bearer,
            @Path("attempt_id") String attemptId);

    @POST("me/learning/attempts/{attempt_id}/writing-feedback/{job_id}/retry")
    Call<JsonObject> retryWritingFeedback(@Header("Authorization") String bearer,
            @Path("attempt_id") String attemptId, @Path("job_id") String jobId);

    @POST("me/learning/attempts/{attempt_id}/writing-feedback/corrections")
    Call<JsonObject> submitWritingCorrection(@Header("Authorization") String bearer,
            @Path("attempt_id") String attemptId, @Body JsonObject body);

    final class StageProgressRequest {
        public final boolean completed;
        public StageProgressRequest(boolean completed) { this.completed = completed; }
    }
}
