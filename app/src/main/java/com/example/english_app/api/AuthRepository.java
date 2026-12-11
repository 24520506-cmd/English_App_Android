package com.example.english_app.api;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.example.english_app.BuildConfig;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import okhttp3.ResponseBody;
import java.util.UUID;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import java.util.function.Function;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Android-facing boundary for the first User API slice. */
public final class AuthRepository {
    public interface Result<T> {
        void success(T value);
        void failure(String code, String message);
    }

    private static AuthRepository instance;
    private final AuthApi authApi;
    private final UserApi userApi;
    private final HomeApi homeApi;
    private final LearningApi learningApi;
    private final ProgressApi progressApi;
    private final ReviewApi reviewApi;
    private final SecureTokenStore store;
    private final Gson gson = new GsonBuilder().serializeNulls().create();
    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService fileExecutor = Executors.newSingleThreadExecutor();
    private String accessToken;
    private boolean refreshRunning;
    private final List<Result<AuthApi.Tokens>> refreshWaiters = new ArrayList<>();

    private AuthRepository(Context context) {
        appContext = context.getApplicationContext();
        store = new SecureTokenStore(context);
        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(BuildConfig.API_BASE_URL)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build();
        authApi = retrofit.create(AuthApi.class);
        userApi = retrofit.create(UserApi.class);
        homeApi = retrofit.create(HomeApi.class);
        learningApi = retrofit.create(LearningApi.class);
        progressApi = retrofit.create(ProgressApi.class);
        reviewApi = retrofit.create(ReviewApi.class);
    }

    public static synchronized AuthRepository get(Context context) {
        if (instance == null) instance = new AuthRepository(context.getApplicationContext());
        return instance;
    }

    public void register(String username, String password, String email,
                         Result<UserApi.Account> result) {
        authApi.register(new AuthApi.RegisterRequest(username, password, email)).enqueue(callback(result));
    }

    public void login(String username, String password, String deviceLabel, Result<AuthApi.Tokens> result) {
        authApi.login(new AuthApi.LoginRequest(username, password, deviceLabel)).enqueue(new Callback<AuthApi.Tokens>() {
            @Override public void onResponse(Call<AuthApi.Tokens> call, Response<AuthApi.Tokens> response) {
                if (!response.isSuccessful() || response.body() == null) {
                    fail(response, result); return;
                }
                acceptTokens(response.body(), result);
            }
            @Override public void onFailure(Call<AuthApi.Tokens> call, Throwable error) {
                result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        });
    }

    public void startPasswordReset(String username, String email,
                                   Result<AuthApi.PasswordResetChallenge> result) {
        startPasswordReset(username, "gmail", email, result);
    }

    public void startPasswordReset(String username, String channel, String contact,
                                   Result<AuthApi.PasswordResetChallenge> result) {
        authApi.startPasswordReset(new AuthApi.RecoveryStartRequest(username, channel, contact))
            .enqueue(callback(result));
    }

    public void resendPasswordReset(String challengeId,
                                    Result<AuthApi.PasswordResetChallenge> result) {
        authApi.resendPasswordReset(challengeId).enqueue(callback(result));
    }

    public void verifyPasswordReset(String challengeId, String otp,
                                    Result<AuthApi.ResetGrant> result) {
        authApi.verifyPasswordReset(challengeId, new AuthApi.RecoveryVerifyRequest(otp))
            .enqueue(callback(result));
    }

    public void completePasswordReset(String resetGrant, String newPassword,
                                      Result<Void> result) {
        authApi.completePasswordReset(new AuthApi.RecoveryCompleteRequest(resetGrant, newPassword))
            .enqueue(new Callback<Void>() {
                @Override public void onResponse(Call<Void> call, Response<Void> response) {
                    if (response.isSuccessful()) result.success(null);
                    else fail(response, result);
                }
                @Override public void onFailure(Call<Void> call, Throwable error) {
                    result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
                }
            });
    }

    public void restore(Result<AuthApi.Tokens> result) {
        synchronized (this) {
            refreshWaiters.add(result);
            if (refreshRunning) return;
            refreshRunning = true;
        }
        final String refresh;
        try { refresh = store.read(); }
        catch (Exception error) {
            store.clear();
            completeRestore(null, "TOKEN_STORAGE_ERROR", "Không thể khôi phục phiên. Vui lòng đăng nhập lại.");
            return;
        }
        if (refresh == null) {
            completeRestore(null, "NO_SESSION", "Chưa có phiên đăng nhập.");
            return;
        }
        authApi.refresh(Collections.singletonMap("refresh_token", refresh)).enqueue(new Callback<AuthApi.Tokens>() {
            @Override public void onResponse(Call<AuthApi.Tokens> call, Response<AuthApi.Tokens> response) {
                if (!response.isSuccessful() || response.body() == null) {
                    UserApi.ApiError error = parseError(response);
                    if (response.code() == 401) { store.clear(); accessToken = null; }
                    completeRestore(null, error.code, error.message);
                    return;
                }
                acceptTokens(response.body(), new Result<AuthApi.Tokens>() {
                    @Override public void success(AuthApi.Tokens value) { completeRestore(value, null, null); }
                    @Override public void failure(String code, String message) { completeRestore(null, code, message); }
                });
            }
            @Override public void onFailure(Call<AuthApi.Tokens> call, Throwable error) {
                completeRestore(null, "NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        });
    }

    private void completeRestore(AuthApi.Tokens tokens, String code, String message) {
        List<Result<AuthApi.Tokens>> waiters;
        synchronized (this) {
            waiters = new ArrayList<>(refreshWaiters);
            refreshWaiters.clear();
            refreshRunning = false;
        }
        for (Result<AuthApi.Tokens> waiter : waiters) {
            if (tokens != null) waiter.success(tokens);
            else waiter.failure(code, message);
        }
    }

    private void acceptTokens(AuthApi.Tokens tokens, Result<AuthApi.Tokens> result) {
        if (tokens.refresh_token == null || tokens.access_token == null) {
            result.failure("INVALID_RESPONSE", "Phản hồi phiên không hợp lệ.");
            return;
        }
        try {
            store.save(tokens.refresh_token);
            accessToken = tokens.access_token;
            result.success(tokens);
        } catch (Exception error) {
            accessToken = null;
            store.clear();
            result.failure("TOKEN_STORAGE_ERROR", "Không thể lưu phiên. Vui lòng đăng nhập lại.");
        }
    }

    public void profile(Result<UserApi.Account> result) {
        profile(result, false);
    }

    private void profile(Result<UserApi.Account> result, boolean retried) {
        if (accessToken == null) { result.failure("NO_SESSION", "Chưa có phiên đăng nhập."); return; }
        userApi.profile("Bearer " + accessToken).enqueue(new Callback<UserApi.Account>() {
            @Override public void onResponse(Call<UserApi.Account> call, Response<UserApi.Account> response) {
                if (response.isSuccessful() && response.body() != null) { result.success(response.body()); return; }
                UserApi.ApiError error = parseError(response);
                if (!retried && response.code() == 401 && "SESSION_INVALID".equals(error.code)) {
                    restore(new Result<AuthApi.Tokens>() {
                        @Override public void success(AuthApi.Tokens value) { profile(result, true); }
                        @Override public void failure(String code, String message) { result.failure(code, message); }
                    });
                } else result.failure(error.code, error.message);
            }
            @Override public void onFailure(Call<UserApi.Account> call, Throwable error) {
                result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        });
    }

    public void startEmailVerification(Result<UserApi.EmailOtpChallenge> result) {
        authenticated(bearer -> userApi.startEmailVerification(bearer), result, false);
    }

    public void resendEmailVerification(String challengeId, Result<UserApi.EmailOtpChallenge> result) {
        authenticated(bearer -> userApi.resendEmailVerification(bearer, challengeId), result, false);
    }

    public void verifyEmail(String challengeId, String code,
                            Result<UserApi.EmailVerificationResult> result) {
        authenticated(bearer -> userApi.verifyEmail(bearer, challengeId,
            new UserApi.OtpCodeRequest(code)), result, false);
    }

    public void startContactChange(String email, String password, Result<UserApi.EmailOtpChallenge> result) {
        authenticated(bearer -> userApi.startContactChange(bearer,
            new UserApi.ContactChangeRequest("email", email, password)), result, false);
    }

    public void resendContactChange(String changeId, Result<UserApi.EmailOtpChallenge> result) {
        authenticated(bearer -> userApi.resendContactChange(bearer, changeId), result, false);
    }

    public void verifyContactChange(String changeId, String code,
                                    Result<UserApi.EmailVerificationResult> result) {
        authenticated(bearer -> userApi.verifyContactChange(bearer, changeId,
            new UserApi.OtpCodeRequest(code)), result, false);
    }

    private interface AuthenticatedCall<T> {
        Call<T> create(String bearer);
    }

    private <T> void authenticated(AuthenticatedCall<T> request, Result<T> result,
                                   boolean retried) {
        if (accessToken == null) {
            result.failure("NO_SESSION", "Chưa có phiên đăng nhập.");
            return;
        }
        request.create("Bearer " + accessToken).enqueue(new Callback<T>() {
            @Override public void onResponse(Call<T> call, Response<T> response) {
                if (response.isSuccessful() && response.body() != null) {
                    result.success(response.body());
                    return;
                }
                UserApi.ApiError error = parseError(response);
                if (!retried && response.code() == 401
                    && "SESSION_INVALID".equals(error.code)) {
                    restore(new Result<AuthApi.Tokens>() {
                        @Override public void success(AuthApi.Tokens value) {
                            authenticated(request, result, true);
                        }
                        @Override public void failure(String code, String message) {
                            result.failure(code, message);
                        }
                    });
                } else result.failure(error.code, error.message);
            }

            @Override public void onFailure(Call<T> call, Throwable error) {
                result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        });
    }

    public void updateProfile(String displayName, Result<UserApi.Account> result) {
        updateProfile(displayName, result, false);
    }

    private void updateProfile(String displayName, Result<UserApi.Account> result, boolean retried) {
        if (accessToken == null) {
            result.failure("NO_SESSION", "Chưa có phiên đăng nhập.");
            return;
        }
        userApi.updateProfile("Bearer " + accessToken,
            new UserApi.UpdateProfileRequest(displayName)).enqueue(new Callback<UserApi.Account>() {
                @Override public void onResponse(Call<UserApi.Account> call,
                                                Response<UserApi.Account> response) {
                    if (response.isSuccessful() && response.body() != null) {
                        result.success(response.body());
                        return;
                    }
                    UserApi.ApiError error = parseError(response);
                    if (!retried && response.code() == 401
                        && "SESSION_INVALID".equals(error.code)) {
                        restore(new Result<AuthApi.Tokens>() {
                            @Override public void success(AuthApi.Tokens value) {
                                updateProfile(displayName, result, true);
                            }
                            @Override public void failure(String code, String message) {
                                result.failure(code, message);
                            }
                        });
                    } else {
                        result.failure(error.code, error.message);
                    }
                }

                @Override public void onFailure(Call<UserApi.Account> call, Throwable error) {
                    result.failure("NETWORK_ERROR",
                        "Không kết nối được máy chủ. Vui lòng thử lại.");
                }
            });
    }

    public void preferences(Result<UserApi.LearnerPreferences> result) {
        preferences(result, false);
    }

    public void topics(Result<HomeApi.TopicsResult> result) {
        homeApi.topics().enqueue(callback(result));
    }

    public void bands(Result<HomeApi.BandsResult> result) {
        homeApi.bands().enqueue(callback(result));
    }

    private void preferences(Result<UserApi.LearnerPreferences> result, boolean retried) {
        if (accessToken == null) {
            result.failure("NO_SESSION", "Chưa có phiên đăng nhập.");
            return;
        }
        userApi.preferences("Bearer " + accessToken).enqueue(new Callback<UserApi.LearnerPreferences>() {
            @Override public void onResponse(Call<UserApi.LearnerPreferences> call,
                                            Response<UserApi.LearnerPreferences> response) {
                if (response.isSuccessful() && response.body() != null) {
                    result.success(response.body());
                    return;
                }
                UserApi.ApiError error = parseError(response);
                if (!retried && response.code() == 401 && "SESSION_INVALID".equals(error.code)) {
                    restore(new Result<AuthApi.Tokens>() {
                        @Override public void success(AuthApi.Tokens value) {
                            preferences(result, true);
                        }
                        @Override public void failure(String code, String message) {
                            result.failure(code, message);
                        }
                    });
                } else result.failure(error.code, error.message);
            }
            @Override public void onFailure(Call<UserApi.LearnerPreferences> call, Throwable error) {
                result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        });
    }

    public void updatePreferences(String band, List<String> topicIds,
                                  Result<Void> result) {
        updatePreferences(band, topicIds, result, false);
    }

    public synchronized String currentAccessToken() { return accessToken; }

    public synchronized void clearSession() {
        accessToken = null;
        store.clear();
    }

    public void currentSession(Result<AuthApi.SessionResult> result) {
        currentSession(result, false);
    }

    private void currentSession(Result<AuthApi.SessionResult> result, boolean retried) {
        if (accessToken == null) { result.failure("NO_SESSION", "Chưa có phiên đăng nhập."); return; }
        authApi.session("Bearer " + accessToken).enqueue(new Callback<AuthApi.SessionResult>() {
            @Override public void onResponse(Call<AuthApi.SessionResult> call, Response<AuthApi.SessionResult> response) {
                if (response.isSuccessful() && response.body() != null) { result.success(response.body()); return; }
                UserApi.ApiError error = parseError(response);
                if (!retried && response.code() == 401) {
                    restore(new Result<AuthApi.Tokens>() {
                        @Override public void success(AuthApi.Tokens value) { currentSession(result, true); }
                        @Override public void failure(String code, String message) { result.failure(code, message); }
                    });
                } else result.failure(error.code, error.message);
            }
            @Override public void onFailure(Call<AuthApi.SessionResult> call, Throwable error) {
                result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        });
    }

    public void sessions(Result<UserApi.SessionsResult> result) { sessions(result, false); }

    private void sessions(Result<UserApi.SessionsResult> result, boolean retried) {
        if (accessToken == null) { result.failure("NO_SESSION", "Chưa có phiên đăng nhập."); return; }
        userApi.sessions("Bearer " + accessToken).enqueue(new Callback<UserApi.SessionsResult>() {
            @Override public void onResponse(Call<UserApi.SessionsResult> call, Response<UserApi.SessionsResult> response) {
                if (response.isSuccessful() && response.body() != null) { result.success(response.body()); return; }
                UserApi.ApiError error = parseError(response);
                if (!retried && response.code() == 401) {
                    restore(new Result<AuthApi.Tokens>() {
                        @Override public void success(AuthApi.Tokens value) { sessions(result, true); }
                        @Override public void failure(String code, String message) { result.failure(code, message); }
                    });
                } else result.failure(error.code, error.message);
            }
            @Override public void onFailure(Call<UserApi.SessionsResult> call, Throwable error) {
                result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        });
    }

    public void revokeSession(String sessionId, Result<Void> result) { revokeSession(sessionId, result, false); }

    private void revokeSession(String sessionId, Result<Void> result, boolean retried) {
        if (accessToken == null) { result.failure("NO_SESSION", "Chưa có phiên đăng nhập."); return; }
        userApi.revokeSession("Bearer " + accessToken, sessionId).enqueue(new Callback<Void>() {
            @Override public void onResponse(Call<Void> call, Response<Void> response) {
                if (response.isSuccessful()) { result.success(null); return; }
                UserApi.ApiError error = parseError(response);
                if (!retried && response.code() == 401) {
                    restore(new Result<AuthApi.Tokens>() {
                        @Override public void success(AuthApi.Tokens value) { revokeSession(sessionId, result, true); }
                        @Override public void failure(String code, String message) { result.failure(code, message); }
                    });
                } else result.failure(error.code, error.message);
            }
            @Override public void onFailure(Call<Void> call, Throwable error) {
                result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        });
    }

    public void revokeAllSessions(Result<Void> result) { revokeAllSessions(result, false); }

    private void revokeAllSessions(Result<Void> result, boolean retried) {
        if (accessToken == null) { result.failure("NO_SESSION", "Chưa có phiên đăng nhập."); return; }
        userApi.revokeAllSessions("Bearer " + accessToken).enqueue(new Callback<Void>() {
            @Override public void onResponse(Call<Void> call, Response<Void> response) {
                if (response.isSuccessful()) { clearSession(); result.success(null); return; }
                UserApi.ApiError error = parseError(response);
                if (!retried && response.code() == 401) {
                    restore(new Result<AuthApi.Tokens>() {
                        @Override public void success(AuthApi.Tokens value) { revokeAllSessions(result, true); }
                        @Override public void failure(String code, String message) { result.failure(code, message); }
                    });
                } else result.failure(error.code, error.message);
            }
            @Override public void onFailure(Call<Void> call, Throwable error) {
                result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        });
    }

    public void changePassword(String currentPassword, String newPassword, Result<Void> result) {
        changePassword(currentPassword, newPassword, result, false);
    }

    private void changePassword(String currentPassword, String newPassword, Result<Void> result, boolean retried) {
        if (accessToken == null) { result.failure("NO_SESSION", "Chưa có phiên đăng nhập."); return; }
        userApi.changePassword("Bearer " + accessToken,
            new UserApi.PasswordChangeRequest(currentPassword, newPassword)).enqueue(new Callback<Void>() {
                @Override public void onResponse(Call<Void> call, Response<Void> response) {
                    if (response.isSuccessful()) { clearSession(); result.success(null); return; }
                    UserApi.ApiError error = parseError(response);
                    if (!retried && response.code() == 401) {
                        restore(new Result<AuthApi.Tokens>() {
                            @Override public void success(AuthApi.Tokens value) {
                                changePassword(currentPassword, newPassword, result, true);
                            }
                            @Override public void failure(String code, String message) { result.failure(code, message); }
                        });
                    } else result.failure(error.code, error.message);
                }
                @Override public void onFailure(Call<Void> call, Throwable error) {
                    result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
                }
            });
    }

    public void lessons(String band, String topic, Result<List<HomeApi.LessonSummary>> result) {
        loadCatalogPage(band, topic, 0, new ArrayList<>(), result, false);
    }

    private void loadCatalogPage(String band, String topic, int page, List<HomeApi.LessonSummary> lessons,
                                 Result<List<HomeApi.LessonSummary>> result, boolean retried) {
        if (accessToken == null) { result.failure("NO_SESSION", "Chưa có phiên đăng nhập."); return; }
        homeApi.catalog("Bearer " + accessToken, band, topic, page, 100).enqueue(new Callback<com.google.gson.JsonElement>() {
            @Override public void onResponse(Call<com.google.gson.JsonElement> call, Response<com.google.gson.JsonElement> response) {
                if (response.isSuccessful() && response.body() != null) {
                    int totalPages;
                    try {
                        lessons.addAll(parseLessons(response.body()));
                        JsonObject pagination = response.body().isJsonObject()
                            ? response.body().getAsJsonObject().getAsJsonObject("pagination") : null;
                        totalPages = pagination == null ? 1 : pagination.get("total_pages").getAsInt();
                    }
                    catch (Exception invalid) {
                        result.failure("INVALID_RESPONSE", "Dữ liệu danh sách bài học không đúng định dạng.");
                        return;
                    }
                    if (page + 1 < totalPages) {
                        loadCatalogPage(band, topic, page + 1, lessons, result, false);
                    } else {
                        result.success(lessons);
                    }
                    return;
                }
                UserApi.ApiError error = parseError(response);
                if (!retried && response.code() == 401) {
                    restore(new Result<AuthApi.Tokens>() {
                        @Override public void success(AuthApi.Tokens value) {
                            loadCatalogPage(band, topic, page, lessons, result, true);
                        }
                        @Override public void failure(String code, String message) { result.failure(code, message); }
                    });
                } else result.failure(error.code, error.message);
            }
            @Override public void onFailure(Call<com.google.gson.JsonElement> call, Throwable error) {
                result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        });
    }

    private List<HomeApi.LessonSummary> parseLessons(com.google.gson.JsonElement response) {
        com.google.gson.JsonArray array = null;
        if (response.isJsonArray()) array = response.getAsJsonArray();
        else if (response.isJsonObject()) {
            com.google.gson.JsonObject object = response.getAsJsonObject();
            String[] collectionKeys = {"lessons", "items", "content", "data", "results"};
            for (String key : collectionKeys) {
                com.google.gson.JsonElement value = object.get(key);
                if (value != null && value.isJsonArray()) { array = value.getAsJsonArray(); break; }
            }
            if (array == null && (object.has("content_id") || object.has("lesson_id"))) {
                array = new com.google.gson.JsonArray();
                array.add(object);
            }
        }
        if (array == null) throw new IllegalArgumentException("Expected a lesson list");
        List<HomeApi.LessonSummary> lessons = new ArrayList<>();
        for (com.google.gson.JsonElement item : array) {
            HomeApi.LessonSummary lesson = gson.fromJson(item, HomeApi.LessonSummary.class);
            if (lesson.learner_status != null) lesson.status = lesson.learner_status;
            lessons.add(lesson);
        }
        return lessons;
    }

    public void lesson(String contentId, Result<com.google.gson.JsonObject> result) {
        lesson(contentId, result, false);
    }

    private void lesson(String contentId, Result<com.google.gson.JsonObject> result, boolean retried) {
        if (accessToken == null) { result.failure("NO_SESSION", "Chưa có phiên đăng nhập."); return; }
        homeApi.lesson("Bearer " + accessToken, contentId).enqueue(new Callback<com.google.gson.JsonObject>() {
            @Override public void onResponse(Call<com.google.gson.JsonObject> call, Response<com.google.gson.JsonObject> response) {
                if (response.isSuccessful() && response.body() != null) { result.success(response.body()); return; }
                UserApi.ApiError error = parseError(response);
                if (!retried && response.code() == 401) {
                    restore(new Result<AuthApi.Tokens>() {
                        @Override public void success(AuthApi.Tokens value) { lesson(contentId, result, true); }
                        @Override public void failure(String code, String message) { result.failure(code, message); }
                    });
                } else result.failure(error.code, error.message);
            }
            @Override public void onFailure(Call<com.google.gson.JsonObject> call, Throwable error) {
                result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        });
    }

    public void lessonAudio(String contentId, Result<File> result) { lessonAudio(contentId, result, false); }

    public void lessonAudioAsset(String contentId, String assetId, Result<File> result) {
        lessonAudioAsset(contentId, assetId, null, result);
    }

    public void lessonAudioAsset(String contentId, String assetId, String attemptId, Result<File> result) {
        lessonAudioAsset(contentId, assetId, attemptId, result, false);
    }

    public void startLearningAttempt(String contentId, Result<JsonObject> result) {
        executeLearning(token -> learningApi.startAttempt(token, contentId, new JsonObject()), result, false);
    }

    public void learningAttempt(String contentId, String attemptId, Result<JsonObject> result) {
        executeLearning(token -> learningApi.attempt(token, contentId, attemptId), result, false);
    }

    public void markVocabularySeen(String contentId, String attemptId, String itemId,
                                   Result<JsonObject> result) {
        JsonObject body = new JsonObject(); body.addProperty("seen", true);
        executeLearning(token -> learningApi.markVocabulary(token, contentId, attemptId, itemId, body), result, false);
    }

    /** Reads the backend's legacy two-stage lesson progress compatibility record. */
    public void lessonStageProgress(String contentId, Result<JsonObject> result) {
        executeLearning(token -> learningApi.lessonProgress(token, contentId), result, false);
    }

    /** Writes one legacy stage flag; current attempt progress remains the primary lesson flow. */
    public void updateLessonStageProgress(String contentId, String stageId, boolean completed,
                                          Result<JsonObject> result) {
        executeLearning(token -> learningApi.setLessonStageProgress(token, contentId, stageId,
                new LearningApi.StageProgressRequest(completed)), result, false);
    }

    public void saveListeningDraft(String contentId, String attemptId, String questionId, String answer,
                                   Result<JsonObject> result) {
        JsonObject body = new JsonObject(); body.addProperty("answer", answer);
        executeLearning(token -> learningApi.saveListeningDraft(token, contentId, attemptId, questionId, body), result, false);
    }

    public void completeListeningAudio(String contentId, String attemptId, String audioAssetId, long playedMs,
                                       Result<JsonObject> result) {
        JsonObject body = new JsonObject(); body.addProperty("audio_asset_id", audioAssetId);
        body.addProperty("played_ms", playedMs);
        executeLearning(token -> learningApi.completeAudio(token, contentId, attemptId, body), result, false);
    }

    public void submitListening(String contentId, String attemptId, String idempotencyKey, JsonArray answers,
                                Result<JsonObject> result) {
        JsonObject body = new JsonObject(); body.addProperty("idempotency_key", idempotencyKey);
        body.add("answers", answers);
        executeLearning(token -> learningApi.submitListening(token, contentId, attemptId, body), result, false);
    }

    public void saveWritingDraft(String contentId, String attemptId, String promptId, String text,
                                 Result<JsonObject> result) {
        JsonObject body = new JsonObject(); body.addProperty("text", text);
        executeLearning(token -> learningApi.saveWritingDraft(token, contentId, attemptId, promptId, body), result, false);
    }

    public void submitWriting(String contentId, String attemptId, String idempotencyKey, JsonArray answers,
                              Result<JsonObject> result) {
        JsonObject body = new JsonObject(); body.addProperty("idempotency_key", idempotencyKey);
        body.add("answers", answers);
        java.util.TimeZone zone = java.util.TimeZone.getDefault();
        long now = System.currentTimeMillis();
        body.addProperty("timezone_id", zone.getID());
        body.addProperty("utc_offset_seconds", zone.getOffset(now) / 1000);
        executeLearning(token -> learningApi.submitWriting(token, contentId, attemptId, body), result, false);
    }

    public void learningHistory(int page, int size, Result<JsonObject> result) {
        executeLearning(token -> learningApi.history(token, page, size), result, false);
    }

    public void writingFeedback(String attemptId, Result<JsonObject> result) {
        executeLearning(token -> learningApi.writingFeedback(token, attemptId), result, false);
    }

    public void retryWritingFeedback(String attemptId, String jobId, Result<JsonObject> result) {
        executeLearning(token -> learningApi.retryWritingFeedback(token, attemptId, jobId), result, false);
    }

    public void submitWritingCorrection(String attemptId, String promptId, String text,
                                        Result<JsonObject> result) {
        JsonObject body = new JsonObject(); body.addProperty("prompt_id", promptId);
        body.addProperty("text", text);
        executeLearning(token -> learningApi.submitWritingCorrection(token, attemptId, body), result, false);
    }

    public void progressSummary(Result<JsonObject> result) {
        executeLearning(token -> progressApi.summary(token), result, false);
    }

    public void ranking(String period, int page, int size, Result<JsonObject> result) {
        executeLearning(token -> progressApi.ranking(token, period, page, size), result, false);
    }

    public void publicName(Result<JsonObject> result) {
        executeLearning(token -> progressApi.publicName(token), result, false);
    }

    public void updatePublicName(String displayName, Result<JsonObject> result) {
        JsonObject body = new JsonObject();
        if (displayName == null || displayName.trim().isEmpty()) body.add("display_name", com.google.gson.JsonNull.INSTANCE);
        else body.addProperty("display_name", displayName);
        executeLearning(token -> progressApi.updatePublicName(token, body), result, false);
    }

    public void reportPublicName(String profileId, String reason, String details,
                                 Result<JsonObject> result) {
        JsonObject body = new JsonObject(); body.addProperty("public_profile_id", profileId);
        body.addProperty("reason", reason); body.addProperty("details", details == null ? "" : details);
        executeLearning(token -> progressApi.reportPublicName(token, body), result, false);
    }

    public void reviewMilestones(Result<JsonObject> result) {
        executeLearning(token -> reviewApi.milestones(token), result, false);
    }

    public void startReview(String sourceAttemptId, Result<JsonObject> result) {
        executeLearning(token -> reviewApi.start(token, sourceAttemptId), result, false);
    }

    public void reviewAttempt(String reviewAttemptId, Result<JsonObject> result) {
        executeLearning(token -> reviewApi.attempt(token, reviewAttemptId), result, false);
    }

    public void reviewAudio(String reviewAttemptId, Result<File> result) {
        reviewAudio(reviewAttemptId, result, false);
    }

    private void reviewAudio(String reviewAttemptId, Result<File> result, boolean retried) {
        if (accessToken == null) { result.failure("NO_SESSION", "Chưa có phiên đăng nhập."); return; }
        reviewApi.audio("Bearer " + accessToken, reviewAttemptId).enqueue(new Callback<ResponseBody>() {
            @Override public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                if (!response.isSuccessful() || response.body() == null) {
                    UserApi.ApiError error = parseError(response);
                    if (!retried && response.code() == 401) {
                        restore(new Result<AuthApi.Tokens>() {
                            @Override public void success(AuthApi.Tokens value) { reviewAudio(reviewAttemptId, result, true); }
                            @Override public void failure(String code, String message) { result.failure(code, message); }
                        });
                    } else result.failure(error.code, error.message);
                    return;
                }
                ResponseBody body = response.body();
                fileExecutor.execute(() -> {
                    File output = new File(appContext.getCacheDir(), "review_audio_"
                        + UUID.nameUUIDFromBytes(reviewAttemptId.getBytes(StandardCharsets.UTF_8)) + ".wav");
                    try (InputStream input = body.byteStream(); FileOutputStream stream = new FileOutputStream(output)) {
                        byte[] buffer = new byte[8192]; int count;
                        while ((count = input.read(buffer)) != -1) stream.write(buffer, 0, count);
                        mainHandler.post(() -> result.success(output));
                    } catch (Exception error) {
                        mainHandler.post(() -> result.failure("AUDIO_DOWNLOAD_ERROR", "Không tải được audio ôn tập."));
                    } finally { body.close(); }
                });
            }
            @Override public void onFailure(Call<ResponseBody> call, Throwable error) {
                result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        });
    }

    public void saveReviewDraft(String reviewAttemptId, String kind, String itemId,
                                JsonElement answer, Result<JsonObject> result) {
        JsonObject body = new JsonObject(); body.add("answer", answer);
        executeLearning(token -> reviewApi.saveDraft(token, reviewAttemptId, kind, itemId, body), result, false);
    }

    public void submitReview(String reviewAttemptId, String key, JsonArray vocabulary,
                             JsonArray listening, String audioAssetId, long playedMs,
                             String writingText, Result<JsonObject> result) {
        JsonObject body = new JsonObject(); body.addProperty("idempotency_key", key);
        body.add("vocabulary", vocabulary); body.add("listening", listening);
        body.addProperty("audio_asset_id", audioAssetId); body.addProperty("played_ms", playedMs);
        body.addProperty("writing_text", writingText);
        executeLearning(token -> reviewApi.submit(token, reviewAttemptId, body), result, false);
    }

    public void reviewHistory(int page, int size, Result<JsonObject> result) {
        executeLearning(token -> reviewApi.history(token, page, size), result, false);
    }

    public void reviewReminderPreferences(Result<JsonObject> result) {
        executeLearning(token -> reviewApi.reminderPreferences(token), result, false);
    }

    public void updateReviewReminderPreference(boolean enabled, Result<JsonObject> result) {
        JsonObject body = new JsonObject(); body.addProperty("enabled", enabled);
        executeLearning(token -> reviewApi.updateReminderPreferences(token, body), result, false);
    }

    /** Registers a device using an actual push token supplied by the platform integration. */
    public void registerReviewReminderDevice(String deviceKey, String pushToken,
                                             Result<JsonObject> result) {
        executeLearning(token -> reviewApi.registerReminderDevice(token,
                new ReviewApi.ReminderDeviceRequest(deviceKey, pushToken)), result, false);
    }

    public void removeReviewReminderDevice(String deviceKey, Result<JsonObject> result) {
        executeLearning(token -> reviewApi.removeReminderDevice(token, deviceKey), result, false);
    }

    private void executeLearning(Function<String, Call<JsonObject>> request, Result<JsonObject> result,
                                 boolean retried) {
        if (accessToken == null) { result.failure("NO_SESSION", "Chưa có phiên đăng nhập."); return; }
        request.apply("Bearer " + accessToken).enqueue(new Callback<JsonObject>() {
            @Override public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                if (response.isSuccessful() && response.body() != null) {
                    result.success(response.body());
                    return;
                }
                UserApi.ApiError error = parseError(response);
                if (!retried && response.code() == 401) {
                    restore(new Result<AuthApi.Tokens>() {
                        @Override public void success(AuthApi.Tokens value) {
                            executeLearning(request, result, true);
                        }
                        @Override public void failure(String code, String message) {
                            result.failure(code, message);
                        }
                    });
                } else result.failure(error.code, error.message);
            }

            @Override public void onFailure(Call<JsonObject> call, Throwable error) {
                result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        });
    }

    private void lessonAudio(String contentId, Result<File> result, boolean retried) {
        if (accessToken == null) { result.failure("NO_SESSION", "Chưa có phiên đăng nhập."); return; }
        homeApi.lessonAudio("Bearer " + accessToken, contentId).enqueue(new Callback<ResponseBody>() {
            @Override public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                if (!response.isSuccessful() || response.body() == null) {
                    UserApi.ApiError error = parseError(response);
                    if (!retried && response.code() == 401) {
                        restore(new Result<AuthApi.Tokens>() {
                            @Override public void success(AuthApi.Tokens value) { lessonAudio(contentId, result, true); }
                            @Override public void failure(String code, String message) { result.failure(code, message); }
                        });
                    } else result.failure(error.code, error.message);
                    return;
                }
                ResponseBody body = response.body();
                String cacheId = UUID.nameUUIDFromBytes(contentId.getBytes(StandardCharsets.UTF_8)).toString();
                cacheAudio(body, "lesson_audio_" + cacheId + ".wav", "Không tải được audio bài học.", result);
            }
            @Override public void onFailure(Call<ResponseBody> call, Throwable error) {
                result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        });
    }

    private void lessonAudioAsset(String contentId, String assetId, String attemptId, Result<File> result,
                                  boolean retried) {
        if (accessToken == null) { result.failure("NO_SESSION", "Chưa có phiên đăng nhập."); return; }
        homeApi.lessonAudioAsset("Bearer " + accessToken, contentId, assetId, attemptId)
                .enqueue(new Callback<ResponseBody>() {
            @Override public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                if (!response.isSuccessful() || response.body() == null) {
                    UserApi.ApiError error = parseError(response);
                    if (!retried && response.code() == 401) {
                        restore(new Result<AuthApi.Tokens>() {
                            @Override public void success(AuthApi.Tokens value) {
                                lessonAudioAsset(contentId, assetId, attemptId, result, true);
                            }
                            @Override public void failure(String code, String message) {
                                result.failure(code, message);
                            }
                        });
                    } else result.failure(error.code, error.message);
                    return;
                }
                String cacheKey = contentId + "\n" + assetId + "\n" + attemptId;
                String cacheId = UUID.nameUUIDFromBytes(cacheKey.getBytes(StandardCharsets.UTF_8)).toString();
                cacheAudio(response.body(), "lesson_audio_asset_" + cacheId + ".wav",
                        "Không tải được audio bài học.", result);
            }
            @Override public void onFailure(Call<ResponseBody> call, Throwable error) {
                result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        });
    }

    private void cacheAudio(ResponseBody body, String fileName, String failureMessage, Result<File> result) {
        fileExecutor.execute(() -> {
            File output = new File(appContext.getCacheDir(), fileName);
            try (InputStream input = body.byteStream(); FileOutputStream stream = new FileOutputStream(output)) {
                byte[] buffer = new byte[8192]; int count;
                while ((count = input.read(buffer)) != -1) stream.write(buffer, 0, count);
                mainHandler.post(() -> result.success(output));
            } catch (Exception error) {
                mainHandler.post(() -> result.failure("AUDIO_DOWNLOAD_ERROR", failureMessage));
            } finally { body.close(); }
        });
    }

    public void reportActivity() {
        final long now = System.currentTimeMillis();
        synchronized (this) {
            if (accessToken == null || now - lastActivityRequestAt < 60_000L) return;
            lastActivityRequestAt = now;
        }
        authApi.activity("Bearer " + accessToken).enqueue(new Callback<Void>() {
            @Override public void onResponse(Call<Void> call, Response<Void> response) { }
            @Override public void onFailure(Call<Void> call, Throwable error) { }
        });
    }

    private long lastActivityRequestAt;

    private void updatePreferences(String band, List<String> topicIds,
                                   Result<Void> result, boolean retried) {
        if (accessToken == null) {
            result.failure("NO_SESSION", "Chưa có phiên đăng nhập.");
            return;
        }
        userApi.updatePreferences("Bearer " + accessToken,
            new UserApi.LearnerPreferencesRequest(band, topicIds))
            .enqueue(new Callback<Void>() {
                @Override public void onResponse(Call<Void> call, Response<Void> response) {
                    if (response.isSuccessful()) {
                        result.success(null);
                        return;
                    }
                    UserApi.ApiError error = parseError(response);
                    if (!retried && response.code() == 401
                        && "SESSION_INVALID".equals(error.code)) {
                        restore(new Result<AuthApi.Tokens>() {
                            @Override public void success(AuthApi.Tokens value) {
                                updatePreferences(band, topicIds, result, true);
                            }
                            @Override public void failure(String code, String message) {
                                result.failure(code, message);
                            }
                        });
                    } else result.failure(error.code, errorMessageWithFields(error));
                }
                @Override public void onFailure(Call<Void> call, Throwable error) {
                    result.failure("NETWORK_ERROR",
                        "Không kết nối được máy chủ. Vui lòng thử lại.");
                }
            });
    }

    public void logout(Result<Void> result) {
        logout(result, false);
    }

    private void logout(Result<Void> result, boolean retried) {
        if (accessToken == null) { result.failure("NO_SESSION", "Chưa có phiên đăng nhập."); return; }
        authApi.logout("Bearer " + accessToken).enqueue(new Callback<Void>() {
            @Override public void onResponse(Call<Void> call, Response<Void> response) {
                if (!response.isSuccessful()) {
                    UserApi.ApiError error = parseError(response);
                    if (!retried && response.code() == 401 && "SESSION_INVALID".equals(error.code)) {
                        restore(new Result<AuthApi.Tokens>() {
                            @Override public void success(AuthApi.Tokens value) { logout(result, true); }
                            @Override public void failure(String code, String message) { result.failure(code, message); }
                        });
                    } else result.failure(error.code, error.message);
                    return;
                }
                accessToken = null;
                store.clear();
                result.success(null);
            }
            @Override public void onFailure(Call<Void> call, Throwable error) {
                result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        });
    }

    private <T> Callback<T> callback(Result<T> result) {
        return new Callback<T>() {
            @Override public void onResponse(Call<T> call, Response<T> response) {
                if (response.isSuccessful() && response.body() != null) result.success(response.body());
                else fail(response, result);
            }
            @Override public void onFailure(Call<T> call, Throwable error) {
                result.failure("NETWORK_ERROR", "Không kết nối được máy chủ. Vui lòng thử lại.");
            }
        };
    }

    private <T> void fail(Response<?> response, Result<T> result) {
        UserApi.ApiError error = parseError(response);
        result.failure(error.code, error.message);
    }

    private UserApi.ApiError parseError(Response<?> response) {
        try {
            if (response.errorBody() != null) {
                UserApi.ErrorBody body = gson.fromJson(response.errorBody().string(), UserApi.ErrorBody.class);
                if (body != null && body.error != null && body.error.code != null) return body.error;
            }
        } catch (Exception ignored) { }
        UserApi.ApiError error = new UserApi.ApiError();
        error.code = "HTTP_" + response.code();
        error.message = "Yêu cầu không thành công. Vui lòng thử lại.";
        return error;
    }

    private String errorMessageWithFields(UserApi.ApiError error) {
        if (error.fields == null || error.fields.isEmpty()) return error.message;
        StringBuilder message = new StringBuilder(error.message == null ? "" : error.message);
        for (java.util.Map.Entry<String, String> field : error.fields.entrySet()) {
            if (message.length() > 0) message.append('\n');
            message.append(field.getKey()).append(": ").append(field.getValue());
        }
        return message.toString();
    }
}
