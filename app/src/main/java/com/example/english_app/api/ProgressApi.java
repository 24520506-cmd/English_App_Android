package com.example.english_app.api;

import com.google.gson.JsonObject;
import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.Body;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Query;

/** Learner progress and ranking endpoints. */
public interface ProgressApi {
    @GET("me/progress") Call<JsonObject> summary(@Header("Authorization") String bearer);

    @GET("me/ranking") Call<JsonObject> ranking(@Header("Authorization") String bearer,
            @Query("period") String period, @Query("page") int page, @Query("size") int size);

    @GET("me/public-name") Call<JsonObject> publicName(@Header("Authorization") String bearer);
    @PUT("me/public-name") Call<JsonObject> updatePublicName(@Header("Authorization") String bearer,
            @Body JsonObject body);
    @POST("me/public-name/reports") Call<JsonObject> reportPublicName(@Header("Authorization") String bearer,
            @Body JsonObject body);
}
