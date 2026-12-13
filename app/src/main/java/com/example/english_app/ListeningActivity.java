package com.example.english_app;

import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import com.example.english_app.api.AuthRepository;
import com.example.english_app.api.LearningDraftStore;
import com.example.english_app.api.LearningAttemptStore;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class ListeningActivity extends LearningBaseActivity {
    private static final class AnswerInput {
        String questionId;
        EditText text;
        RadioGroup choices;
        List<String> options = new ArrayList<>();
        Runnable pendingSave;
        boolean saveInFlight;
        String queuedValue;

        String value() {
            if (choices != null) {
                int checked = choices.getCheckedRadioButtonId();
                if (checked == -1) return "";
                RadioButton selected = choices.findViewById(checked);
                return selected == null ? "" : selected.getText().toString();
            }
            return text == null ? "" : text.getText().toString().trim();
        }

        void restore(String value) {
            if (choices != null) {
                for (int i = 0; i < choices.getChildCount(); i++) {
                    View child = choices.getChildAt(i);
                    if (child instanceof RadioButton && value.equals(((RadioButton) child).getText().toString())) {
                        choices.check(child.getId());
                        return;
                    }
                }
            } else if (text != null) text.setText(value);
        }
    }

    private final List<AnswerInput> inputs = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable playbackTicker = new Runnable() {
        @Override public void run() {
            if (player == null || !player.isPlaying()) return;
            int duration = player.getDuration();
            int position = player.getCurrentPosition();
            if (duration > 0) audioProgress.setProgress(position * 100 / duration);
            audioTime.setText(formatTime(position) + " / " + formatTime(duration));
            handler.postDelayed(this, 250L);
        }
    };
    private String contentId, attemptId, audioAssetId;
    private JsonObject lesson;
    private MediaPlayer player;
    private boolean audioCompleted, playerPrepared, submitting, restoringSnapshot;
    private JsonArray submissionAnswers;
    private long playedMs;
    private TextView notice, audioBody, audioTime;
    private ProgressBar audioProgress;
    private Button playButton;
    private View submitButton;

    @Override protected int layout() { return R.layout.activity_listening; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        contentId = getIntent().getStringExtra(LessonDetailActivity.EXTRA_CONTENT_ID);
        attemptId = getIntent().getStringExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID);
        String lessonJson = getIntent().getStringExtra(LessonDetailActivity.EXTRA_LESSON_JSON);
        try { lesson = lessonJson == null ? new JsonObject() : com.google.gson.JsonParser.parseString(lessonJson).getAsJsonObject(); }
        catch (Exception ignored) { lesson = new JsonObject(); }

        notice = findViewById(R.id.notice);
        audioBody = findViewById(R.id.audioBody);
        audioTime = findViewById(R.id.audioTime);
        audioProgress = findViewById(R.id.audioProgress);
        playButton = findViewById(R.id.play);
        submitButton = findViewById(R.id.submit);
        JsonObject listening = object(lesson.get("listening"));
        audioAssetId = string(listening, "audio_asset_id");
        buildQuestions(listening);
        findViewById(R.id.question1).setVisibility(View.GONE);
        findViewById(R.id.gap).setVisibility(View.GONE);
        ((TextView) findViewById(R.id.title)).setText(string(lesson, "title") == null ? "Luyện nghe" : string(lesson, "title"));

        playButton.setOnClickListener(v -> toggleAudio());
        submitButton.setOnClickListener(v -> {
            if (submitting) {
                submitButton.setEnabled(false);
                submitToServer();
            }
            else submitAnswers();
        });
        if (contentId == null || attemptId == null) {
            showError("Thiếu thông tin lượt học. Hãy mở bài học lại từ trang chủ.");
            submitButton.setEnabled(false);
        } else loadAttemptSnapshot();
    }

    private void buildQuestions(JsonObject listening) {
        LinearLayout column = findViewById(R.id.contentColumn);
        int before = column.indexOfChild(findViewById(R.id.question1));
        if (before < 0) before = column.indexOfChild(findViewById(R.id.notice));
        JsonElement questionsValue = listening.get("questions");
        if (questionsValue == null || !questionsValue.isJsonArray()) return;
        JsonArray questions = questionsValue.getAsJsonArray();
        for (int i = 0; i < questions.size(); i++) {
            JsonObject question = object(questions.get(i));
            AnswerInput input = new AnswerInput();
            input.questionId = string(question, "question_id");
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(16), dp(14), dp(16), dp(14));
            card.setBackgroundResource(R.drawable.lv_panel);
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
            cardParams.topMargin = dp(10);
            column.addView(card, before + i, cardParams);
            TextView title = new TextView(this);
            title.setText("Câu " + (i + 1));
            title.setTextColor(0xfff4f6ff); title.setTextSize(15); title.setTypeface(null, android.graphics.Typeface.BOLD);
            card.addView(title);
            TextView body = new TextView(this);
            String prompt = string(question, "question", "sentence");
            body.setText(prompt == null ? "Nghe và trả lời câu hỏi." : prompt);
            body.setTextColor(0xffb8c4e1); body.setTextSize(14); body.setPadding(0, dp(6), 0, dp(6));
            card.addView(body);
            JsonElement optionsValue = question.get("options");
            if (optionsValue != null && optionsValue.isJsonArray() && optionsValue.getAsJsonArray().size() > 0) {
                input.choices = new RadioGroup(this);
                input.choices.setOrientation(RadioGroup.VERTICAL);
                for (JsonElement option : optionsValue.getAsJsonArray()) {
                    String choice = option.isJsonPrimitive() ? option.getAsString() : "";
                    if (choice.isEmpty()) continue;
                    input.options.add(choice);
                    RadioButton radio = new RadioButton(this);
                    radio.setId(View.generateViewId()); radio.setText(choice);
                    radio.setTextColor(0xfff4f6ff); input.choices.addView(radio);
                }
                input.choices.setOnCheckedChangeListener((group, checkedId) -> {
                    if (!restoringSnapshot) scheduleDraftSave(input);
                });
                card.addView(input.choices);
            } else {
                input.text = new EditText(this);
                input.text.setSingleLine(true); input.text.setHint("Nhập câu trả lời");
                input.text.setTextColor(0xfff4f6ff); input.text.setHintTextColor(0xffb8c4e1);
                input.text.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                        if (!restoringSnapshot) scheduleDraftSave(input);
                    }
                    @Override public void afterTextChanged(Editable s) { }
                });
                card.addView(input.text);
            }
            inputs.add(input);
        }
    }

    private void loadAttemptSnapshot() {
        restoreLocalDrafts();
        AuthRepository.get(this).learningAttempt(contentId, attemptId,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) {
                    if (isFinishing() || submitting) return;
                    restoringSnapshot = true;
                    JsonElement progressElement = response.get("progress");
                    JsonObject progress = object(progressElement);
                    audioCompleted = progress.has("audio_completed") && progress.get("audio_completed").getAsBoolean();
                    if (audioCompleted) audioBody.setText("Audio đã được xác nhận hoàn tất.");
                    JsonElement draftsElement = response.get("listening_drafts");
                    if (draftsElement != null && draftsElement.isJsonArray()) {
                        for (JsonElement element : draftsElement.getAsJsonArray()) {
                            JsonObject draft = object(element);
                            String id = string(draft, "item_id");
                            String answer = string(object(draft.get("answer")), "answer");
                            for (AnswerInput input : inputs) if (id != null && id.equals(input.questionId)) input.restore(answer == null ? "" : answer);
                        }
                    }
                    restoreLocalDrafts();
                    restoringSnapshot = false;
                    syncLocalDrafts();
                }
                @Override public void failure(String code, String message) {
                    if (isFinishing() || submitting) return;
                    syncLocalDrafts();
                    if (!isFinishing()) notice.setText("Đang khôi phục bản nháp trên thiết bị.");
                }
            });
    }

    private void restoreLocalDrafts() {
        boolean wasRestoring = restoringSnapshot;
        restoringSnapshot = true;
        LearningDraftStore localDrafts = new LearningDraftStore(this);
        for (AnswerInput input : inputs) {
            String local = localDrafts.read(attemptId, "listening", input.questionId);
            if (local != null) input.restore(local);
        }
        restoringSnapshot = wasRestoring;
    }

    private void syncLocalDrafts() {
        LearningDraftStore localDrafts = new LearningDraftStore(this);
        for (AnswerInput input : inputs) {
            String local = localDrafts.read(attemptId, "listening", input.questionId);
            if (local != null) scheduleDraftSave(input);
        }
    }

    private void toggleAudio() {
        if (player != null) {
            if (!playerPrepared) return;
            if (player.isPlaying()) {
                player.pause();
                handler.removeCallbacks(playbackTicker);
                playButton.setText("▶ Tiếp tục audio");
                audioBody.setText("Audio đã tạm dừng.");
            } else {
                player.start();
                handler.post(playbackTicker);
                playButton.setText("Ⅱ Tạm dừng");
                audioBody.setText("Audio đang phát.");
            }
            return;
        }
        playAudio();
    }

    private void playAudio() {
        if (audioAssetId == null || contentId == null) { showError("Bài học chưa có audio."); return; }
        playButton.setEnabled(false);
        playButton.setText("Đang tải audio…");
        audioBody.setText("Đang tải audio…");
        AuthRepository.Result<File> audioResult = new AuthRepository.Result<File>() {
            @Override public void success(File file) {
                if (isFinishing()) return;
                releasePlayer();
                try {
                    player = new MediaPlayer();
                    player.setDataSource(file.getAbsolutePath());
                    player.setOnPreparedListener(mp -> {
                        playerPrepared = true;
                        playButton.setEnabled(true);
                        playButton.setText("Ⅱ Tạm dừng");
                        audioProgress.setProgress(0); audioTime.setText("Đang phát audio");
                        audioBody.setText("Audio đang phát."); mp.start(); handler.post(playbackTicker);
                    });
                    player.setOnCompletionListener(mp -> {
                        handler.removeCallbacks(playbackTicker);
                        playedMs = Math.max(1, mp.getDuration());
                        audioProgress.setProgress(100); audioTime.setText("Đã phát xong");
                        audioBody.setText("Đang xác nhận tiến độ nghe…");
                        playButton.setText("↻ Nghe lại audio");
                        completeAudioOnServer(); releasePlayer();
                    });
                    player.setOnErrorListener((mp, what, extra) -> {
                        playButton.setEnabled(true); playButton.setText("▶ Thử phát lại");
                        showError("Không phát được audio."); releasePlayer(); return true;
                    });
                    player.prepareAsync();
                } catch (Exception error) {
                    playButton.setEnabled(true); playButton.setText("▶ Thử phát lại");
                    showError("Không phát được audio."); releasePlayer();
                }
            }
            @Override public void failure(String code, String message) {
                playButton.setEnabled(true); playButton.setText("▶ Thử phát lại"); showError(message);
            }
        };
        AuthRepository.get(this).lessonAudioAsset(contentId, audioAssetId, attemptId, audioResult);
    }

    private void completeAudioOnServer() {
        if (playedMs <= 0) { showError("Không xác định được thời lượng audio."); return; }
        AuthRepository.get(this).completeListeningAudio(contentId, attemptId, audioAssetId, playedMs,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) { audioCompleted = true; playButton.setEnabled(true); playButton.setText("↻ Nghe lại audio"); audioBody.setText("Đã nghe hết audio và lưu tiến độ."); }
                @Override public void failure(String code, String message) { playButton.setEnabled(true); playButton.setText("↻ Nghe lại audio"); showError(message); audioBody.setText("Audio đã phát hết. Chạm phát lại để xác nhận với máy chủ."); }
            });
    }

    private void submitAnswers() {
        if (submitting) return;
        for (AnswerInput input : inputs) if (TextUtils.isEmpty(input.value())) { showError("Vui lòng trả lời tất cả câu hỏi nghe."); return; }
        submitting = true;
        submitButton.setEnabled(false);
        if (submitButton instanceof Button) ((Button) submitButton).setText("Đang nộp bài nghe…");
        notice.setText("Đang gửi câu trả lời lên máy chủ…");
        for (AnswerInput input : inputs) {
            if (input.pendingSave != null) handler.removeCallbacks(input.pendingSave);
            input.pendingSave = null;
            input.queuedValue = null;
            if (input.text != null) input.text.setEnabled(false);
            if (input.choices != null) for (int i = 0; i < input.choices.getChildCount(); i++) input.choices.getChildAt(i).setEnabled(false);
        }
        submitToServer();
    }

    private void scheduleDraftSave(AnswerInput input) {
        if (contentId == null || attemptId == null || submitting || input.questionId == null) return;
        if (input.pendingSave != null) handler.removeCallbacks(input.pendingSave);
        String answerNow = input.value();
        new LearningDraftStore(this).save(attemptId, "listening", input.questionId, answerNow);
        input.pendingSave = () -> {
            input.pendingSave = null;
            saveDraft(input, answerNow);
        };
        handler.postDelayed(input.pendingSave, 700L);
    }

    private void saveDraft(AnswerInput input, String value) {
        if (submitting || contentId == null || attemptId == null || isFinishing()) return;
        if (input.saveInFlight) { input.queuedValue = value; return; }
        input.saveInFlight = true;
        AuthRepository.get(this).saveListeningDraft(contentId, attemptId, input.questionId, value,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) {
                    new LearningDraftStore(ListeningActivity.this).clearIfMatches(attemptId, "listening", input.questionId, value);
                    finishDraftSave(input, value, true);
                }
                @Override public void failure(String code, String message) {
                    finishDraftSave(input, value, false);
                }
            });
    }

    private void finishDraftSave(AnswerInput input, String sentValue, boolean success) {
        input.saveInFlight = false;
        if (submitting || isFinishing()) return;
        String latest = new LearningDraftStore(this).read(attemptId, "listening", input.questionId);
        String queued = input.queuedValue;
        input.queuedValue = null;
        if (queued != null && !queued.equals(sentValue)) saveDraft(input, queued);
        else if (!success) notice.setText("Đang giữ bản nháp trên thiết bị để đồng bộ lại.");
        else if (latest == null) notice.setText("Đã đồng bộ bản nháp câu nghe.");
        else if (!latest.equals(sentValue)) saveDraft(input, latest);
    }

    private void submitToServer() {
        if (submissionAnswers == null) {
            submissionAnswers = new JsonArray();
            for (AnswerInput input : inputs) {
                JsonObject answer = new JsonObject();
                answer.addProperty("question_id", input.questionId);
                answer.addProperty("answer", input.value());
                submissionAnswers.add(answer);
            }
        }
        LearningAttemptStore store = new LearningAttemptStore(this);
        String key = store.getOrCreateSubmissionKey(attemptId, "listening");
        AuthRepository.get(this).submitListening(contentId, attemptId, key, submissionAnswers,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) {
                    store.clearSubmissionKey(attemptId, "listening");
                    new LearningDraftStore(ListeningActivity.this).clearKind(attemptId, "listening");
                    android.content.Intent intent = flowIntent(ListeningResultActivity.class);
                    intent.putExtra(ListeningResultActivity.EXTRA_RESULT_JSON, response.toString());
                    startActivity(intent); finish();
                }
                @Override public void failure(String code, String message) {
                    submitButton.setEnabled(true);
                    if (submitButton instanceof Button) ((Button) submitButton).setText("Nộp lại bài nghe  →");
                    if ("VALIDATION_ERROR".equals(code)) {
                        store.clearSubmissionKey(attemptId, "listening");
                        submissionAnswers = null;
                        submitting = false;
                        syncLocalDrafts();
                        if (submitButton instanceof Button) ((Button) submitButton).setText("Nộp bài nghe  →");
                        for (AnswerInput input : inputs) {
                            if (input.text != null) input.text.setEnabled(true);
                            if (input.choices != null) for (int i = 0; i < input.choices.getChildCount(); i++) input.choices.getChildAt(i).setEnabled(true);
                        }
                    }
                    showError(message);
                }
            });
    }

    private android.content.Intent flowIntent(Class<?> target) {
        android.content.Intent intent = new android.content.Intent(this, target);
        intent.putExtra(LessonDetailActivity.EXTRA_CONTENT_ID, contentId);
        intent.putExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID, attemptId);
        intent.putExtra(LessonDetailActivity.EXTRA_LESSON_JSON, lesson.toString());
        String topic = getIntent().getStringExtra(LessonDetailActivity.EXTRA_TOPIC_ID);
        if (topic != null) intent.putExtra(LessonDetailActivity.EXTRA_TOPIC_ID, topic);
        return intent;
    }

    private void showError(String value) { if (notice != null) notice.setText(value == null ? "Yêu cầu chưa thành công." : value); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private JsonObject object(JsonElement value) { return value != null && value.isJsonObject() ? value.getAsJsonObject() : new JsonObject(); }
    private String string(JsonObject object, String... keys) {
        if (object == null) return null;
        for (String key : keys) if (object.has(key) && !object.get(key).isJsonNull()) {
            String value = object.get(key).getAsString(); if (!value.trim().isEmpty()) return value;
        }
        return null;
    }
    private String formatTime(int ms) { int seconds = Math.max(0, ms / 1000); return String.format(java.util.Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60); }
    private void releasePlayer() {
        handler.removeCallbacks(playbackTicker);
        if (player != null) {
            try { if (player.isPlaying()) player.stop(); } catch (Exception ignored) { }
            player.release(); player = null;
        }
        playerPrepared = false;
    }
    @Override protected void onDestroy() {
        for (AnswerInput input : inputs) if (input.pendingSave != null) handler.removeCallbacks(input.pendingSave);
        releasePlayer(); super.onDestroy();
    }
}
