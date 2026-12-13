package com.example.english_app;

import android.media.MediaPlayer;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import com.example.english_app.api.AuthRepository;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.File;

public class LessonDetailActivity extends UserSessionActivity {
    public static final String EXTRA_CONTENT_ID = "lesson_content_id";
    public static final String EXTRA_TOPIC_ID = "learning_topic_id";
    public static final String EXTRA_ATTEMPT_ID = "lesson_attempt_id";
    public static final String EXTRA_HAS_AUDIO = "lesson_has_audio";
    public static final String EXTRA_LESSON_JSON = "lesson_json";
    private String contentId;
    private String topicId;
    private MediaPlayer player;
    private TextView audioStatus;
    private JsonObject lessonPayload;
    private String audioAssetId;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_lesson_detail);
        contentId = getIntent().getStringExtra(EXTRA_CONTENT_ID);
        topicId = getIntent().getStringExtra(EXTRA_TOPIC_ID);
        audioStatus = findViewById(R.id.lessonAudioStatus);
        View play = findViewById(R.id.btnPlayAudio);
        play.setVisibility(View.GONE);
        findViewById(R.id.lessonBack).setOnClickListener(v -> finish());
        View start = findViewById(R.id.startLesson);
        start.setEnabled(false);
        start.setOnClickListener(v -> startAttempt());
        play.setOnClickListener(v -> loadAndPlayAudio());
        if (contentId == null || contentId.trim().isEmpty()) {
            ((TextView) findViewById(R.id.lessonContent)).setText("Không có mã bài học.");
            play.setVisibility(View.GONE);
            return;
        }
        loadLesson();
    }

    private void loadLesson() {
        AuthRepository.get(this).lesson(contentId,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject lesson) {
                    if (isFinishing()) return;
                    lessonPayload = lesson;
                    String title = text(lesson, "title", "name");
                    String band = text(lesson, "band");
                    String topic = text(lesson, "topic");
                    ((TextView) findViewById(R.id.lessonTitle)).setText(
                        title == null ? "Bài học" : title);
                    ((TextView) findViewById(R.id.lessonBadge)).setText(
                        (band == null ? "Bài học" : "IELTS Band " + band)
                            + (topic == null ? "" : " · " + topic));
                    String description = text(lesson, "description", "objective");
                    String cefr = text(lesson, "cefr_reference");
                    ((TextView) findViewById(R.id.lessonMeta)).setText(
                        cefr == null ? "Tham chiếu theo thang IELTS." : "CEFR tương đương: " + cefr);
                    ((TextView) findViewById(R.id.lessonContent)).setText(description == null
                        ? "Mở bài học để xem từ vựng, luyện nghe và luyện viết." : description);
                    findViewById(R.id.startLesson).setEnabled(true);
                    JsonElement listeningValue = lesson.get("listening");
                    JsonObject listening = listeningValue != null && listeningValue.isJsonObject()
                        ? listeningValue.getAsJsonObject() : new JsonObject();
                    audioAssetId = text(listening, "audio_asset_id");
                    boolean hasAudio = audioAssetId != null || (lesson.has("has_audio")
                        && !lesson.get("has_audio").isJsonNull() && lesson.get("has_audio").getAsBoolean());
                    findViewById(R.id.btnPlayAudio).setVisibility(hasAudio ? View.VISIBLE : View.GONE);
                    if (!hasAudio) audioStatus.setText("Bài học chưa có audio.");
                }
                @Override public void failure(String code, String message) {
                    if (!isFinishing()) ((TextView) findViewById(R.id.lessonContent)).setText(message);
                }
            });
    }

    private String text(JsonObject object, String... keys) {
        for (String key : keys) {
            JsonElement value = object.get(key);
            if (value != null && !value.isJsonNull() && value.isJsonPrimitive()) {
                String result = value.getAsString();
                if (!result.trim().isEmpty()) return result;
            }
        }
        return null;
    }

    private void loadAndPlayAudio() {
        findViewById(R.id.btnPlayAudio).setEnabled(false);
        audioStatus.setText("Đang tải audio WAV…");
        AuthRepository.Result<File> callback = new AuthRepository.Result<File>() {
            @Override public void success(File file) {
                if (isFinishing()) return;
                try {
                    releasePlayer();
                    player = new MediaPlayer();
                    player.setDataSource(file.getAbsolutePath());
                    player.setOnPreparedListener(MediaPlayer::start);
                    player.setOnCompletionListener(mp -> {
                        audioStatus.setText("Đã phát xong audio.");
                        releasePlayer();
                    });
                    player.setOnErrorListener((mp, what, extra) -> {
                        audioStatus.setText("Không phát được file audio.");
                        releasePlayer();
                        return true;
                    });
                    player.prepareAsync();
                    audioStatus.setText("Đang chuẩn bị phát…");
                } catch (Exception error) {
                    audioStatus.setText("Không phát được file audio.");
                    releasePlayer();
                } finally { findViewById(R.id.btnPlayAudio).setEnabled(true); }
            }
            @Override public void failure(String code, String message) {
                if (isFinishing()) return;
                audioStatus.setText(message);
                findViewById(R.id.btnPlayAudio).setEnabled(true);
            }
        };
        if (audioAssetId != null) AuthRepository.get(this).lessonAudioAsset(contentId, audioAssetId, callback);
        else AuthRepository.get(this).lessonAudio(contentId, callback);
    }

    private void startAttempt() {
        if (lessonPayload == null || contentId == null) return;
        View start = findViewById(R.id.startLesson);
        start.setEnabled(false);
        audioStatus.setText("Đang mở lượt học…");
        AuthRepository.get(this).startLearningAttempt(contentId,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject attempt) {
                    if (isFinishing()) return;
                    String attemptId = text(attempt, "attempt_id");
                    String attemptContentId = text(attempt, "content_id");
                    JsonObject snapshot = attempt.has("lesson") && attempt.get("lesson").isJsonObject()
                        ? attempt.getAsJsonObject("lesson") : lessonPayload;
                    if (attemptId == null || attemptContentId == null) {
                        audioStatus.setText("Máy chủ chưa trả mã lượt học. Vui lòng thử lại.");
                        start.setEnabled(true);
                        return;
                    }
                    new com.example.english_app.api.LearningAttemptStore(LessonDetailActivity.this)
                        .saveAttempt(attemptContentId, attemptId);
                    String step = text(attempt, "current_step");
                    start.setEnabled(true);
                    ((TextView) start).setText("Tiếp tục học  →");
                    audioStatus.setText("Lượt học đã mở. Bạn có thể tiếp tục từ bước hiện tại.");
                    Class<?> target = "listening".equals(step) ? ListeningActivity.class
                        : "writing".equals(step) ? WritingActivity.class
                        : "completed".equals(step) ? LessonCompleteActivity.class : VocabularyActivity.class;
                    android.content.Intent intent = new android.content.Intent(LessonDetailActivity.this, target);
                    intent.putExtra(EXTRA_CONTENT_ID, attemptContentId);
                    intent.putExtra(EXTRA_ATTEMPT_ID, attemptId);
                    intent.putExtra(EXTRA_LESSON_JSON, snapshot.toString());
                    if (topicId != null) intent.putExtra(EXTRA_TOPIC_ID, topicId);
                    startActivity(intent);
                }
                @Override public void failure(String code, String message) {
                    if (isFinishing()) return;
                    audioStatus.setText(message == null ? "Không mở được bài học." : message);
                    start.setEnabled(true);
                }
            });
    }

    private void releasePlayer() {
        if (player != null) {
            try { if (player.isPlaying()) player.stop(); } catch (IllegalStateException ignored) { }
            player.release();
            player = null;
        }
    }

    @Override protected void onDestroy() {
        releasePlayer();
        super.onDestroy();
    }
}
