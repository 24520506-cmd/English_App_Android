package com.example.english_app.api;

import com.google.gson.JsonObject;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Query;

/** Learner review milestones and review attempts. */
public interface ReviewApi {
    @GET("me/reviews") Call<JsonObject> milestones(@Header("Authorization") String bearer);
    @POST("me/reviews/{source_attempt_id}") Call<JsonObject> start(
            @Header("Authorization") String bearer, @Path("source_attempt_id") String sourceAttemptId);
    @GET("me/reviews/attempts/{review_attempt_id}") Call<JsonObject> attempt(
            @Header("Authorization") String bearer, @Path("review_attempt_id") String reviewAttemptId);
    @GET("me/reviews/attempts/{review_attempt_id}/audio") Call<ResponseBody> audio(
            @Header("Authorization") String bearer, @Path("review_attempt_id") String reviewAttemptId);
    @PUT("me/reviews/attempts/{review_attempt_id}/drafts/{kind}/{item_id}") Call<JsonObject> saveDraft(
            @Header("Authorization") String bearer, @Path("review_attempt_id") String reviewAttemptId,
            @Path("kind") String kind, @Path("item_id") String itemId, @Body JsonObject body);
    @POST("me/reviews/attempts/{review_attempt_id}/submissions") Call<JsonObject> submit(
            @Header("Authorization") String bearer, @Path("review_attempt_id") String reviewAttemptId,
            @Body JsonObject body);
    @GET("me/review-history") Call<JsonObject> history(@Header("Authorization") String bearer,
            @Query("page") int page, @Query("size") int size);
    @GET("me/review-reminders") Call<JsonObject> reminderPreferences(@Header("Authorization") String bearer);
    @PUT("me/review-reminders") Call<JsonObject> updateReminderPreferences(
            @Header("Authorization") String bearer, @Body JsonObject body);
    @PUT("me/review-reminders/devices") Call<JsonObject> registerReminderDevice(
            @Header("Authorization") String bearer, @Body ReminderDeviceRequest request);
    @DELETE("me/review-reminders/devices/{device_key}") Call<JsonObject> removeReminderDevice(
            @Header("Authorization") String bearer, @Path("device_key") String deviceKey);

    final class ReminderDeviceRequest {
        public final String device_key;
        public final String push_token;
        public ReminderDeviceRequest(String deviceKey, String pushToken) {
            this.device_key = deviceKey;
            this.push_token = pushToken;
        }
    }
}
