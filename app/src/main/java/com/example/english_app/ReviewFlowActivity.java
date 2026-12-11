package com.example.english_app;

import android.Manifest;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Build;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;

import com.example.english_app.api.AuthRepository;
import com.example.english_app.api.LearningAttemptStore;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.File;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Server-backed review milestones and review attempts. */
public class ReviewFlowActivity extends UserSessionActivity {
    public static final String EXTRA_PAGE = "review_page";
    private static final String STATE_PAGE = "review_page_state";
    private static final String STATE_SOURCE = "review_source_attempt";
    private static final String STATE_ATTEMPT = "review_attempt_id";
    private static final int REQUEST_REVIEW_NOTIFICATIONS = 7401;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<String> seenVocabulary = new HashSet<>();
    private String sourceAttemptId, reviewAttemptId, audioAssetId;
    private JsonObject attempt = new JsonObject();
    private JsonObject submissionResult;
    private JsonArray vocabulary = new JsonArray();
    private JsonArray questions = new JsonArray();
    private int page;
    private long playedMs;
    private MediaPlayer player;
    private File audioFile;
    private boolean audioReady, submitting;
    private TextView status;
    private LinearLayout column;
    private EditText[] listeningInputs = new EditText[0];
    private EditText writingInput;
    private String[] submittedListening;
    private String submittedWriting;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { navigateBack(); }
        });
        getWindow().setStatusBarColor(0xff151932);
        getWindow().setNavigationBarColor(0xff151932);
        page = state == null ? 0 : state.getInt(STATE_PAGE, 0);
        sourceAttemptId = state == null ? null : state.getString(STATE_SOURCE);
        reviewAttemptId = state == null ? null : state.getString(STATE_ATTEMPT);
        showPage(page);
        if (reviewAttemptId != null && page > 0 && page < 6) loadAttempt(page);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt(STATE_PAGE, page);
        out.putString(STATE_SOURCE, sourceAttemptId);
        out.putString(STATE_ATTEMPT, reviewAttemptId);
        super.onSaveInstanceState(out);
    }

    private void showPage(int next) {
        stopPlayer();
        page = next;
        setContentView(R.layout.activity_review);
        column = findViewById(R.id.contentColumn);
        column.removeAllViews();
        TextView back = text("‹  Quay lại", 14, 0xff77e5c2, true);
        back.setPadding(0, dp(8), 0, dp(8));
        back.setOnClickListener(v -> navigateBack());
        column.addView(back);
        if (page == 0) renderMilestones();
        else if (page == 1) renderDetail();
        else if (page == 2) renderVocabulary();
        else if (page == 3) renderListening();
        else if (page == 4) renderWriting();
        else if (page == 5) renderResult();
        else renderReviewHistory();
    }

    private void renderMilestones() {
        addTitle("Ôn tập theo lịch");
        addBody("Các mốc D+1, D+3 và D+7 được tải từ tài khoản của bạn.");
        status = addBody("Đang tải lịch ôn…");
        AuthRepository.get(this).reviewMilestones(new AuthRepository.Result<JsonObject>() {
            @Override public void success(JsonObject response) {
                if (isFinishing() || page != 0) return;
                column.removeView(status);
                JsonArray items = array(response, "items");
                ReviewReminderScheduler.schedule(ReviewFlowActivity.this, items);
                if (items.size() == 0) {
                    addBody("Chưa có mốc ôn. Hoàn thành một bài học để tạo lịch ôn.");
                    return;
                }
                int dueCount = 0;
                for (JsonElement value : items) {
                    if (!value.isJsonObject()) continue;
                    JsonObject item = value.getAsJsonObject();
                    String source = string(item, "source_attempt_id");
                    String state = string(item, "status");
                    if (!"due_today".equals(state)) continue;
                    dueCount++;
                    LinearLayout card = card();
                    card.addView(text(string(item, "lesson_title"), 16, 0xfff7f8ff, true));
                    card.addView(text("Mốc D+" + string(item, "milestone_day") + " · "
                        + string(item, "due_local_date"), 13, 0xffc4cde8, false));
                    card.addView(text(statusLabel(state), 13, statusColor(state), true));
                    if (!"revoked".equals(state) && source != null) {
                        TextView open = button("Ôn bài này  →");
                        open.setOnClickListener(v -> startReview(source));
                        card.addView(open);
                    }
                    column.addView(card);
                }
                if (dueCount == 0) addBody("Hôm nay chưa có mốc ôn đến hạn. Mốc sắp tới sẽ được nhắc vào đúng ngày.");
                TextView history = button("Xem lịch sử ôn");
                history.setOnClickListener(v -> loadReviewHistory());
                column.addView(history);
                TextView reminders = button("Cài đặt nhắc ôn");
                reminders.setOnClickListener(v -> loadReminderPreference());
                column.addView(reminders);
            }
            @Override public void failure(String code, String message) {
                if (isFinishing() || page != 0) return;
                status.setText(message == null ? "Không tải được lịch ôn." : message);
                status.setOnClickListener(v -> showPage(0));
            }
        });
    }

    private void startReview(String sourceId) {
        sourceAttemptId = sourceId;
        status = addBody("Đang mở lượt ôn…");
        AuthRepository.get(this).startReview(sourceId, new AuthRepository.Result<JsonObject>() {
            @Override public void success(JsonObject response) {
                if (isFinishing()) return;
                reviewAttemptId = string(response, "review_attempt_id");
                attempt = response;
                if (reviewAttemptId == null) {
                    status.setText("Máy chủ chưa trả mã lượt ôn. Chạm để thử lại.");
                    status.setOnClickListener(v -> startReview(sourceId));
                    return;
                }
                if (object(response, "submission") != null) {
                    submissionResult = object(response, "submission");
                    showPage(5);
                } else showPage(1);
            }
            @Override public void failure(String code, String message) {
                status.setText(message == null ? "Không mở được lượt ôn." : message);
            }
        });
    }

    private void loadAttempt(int returnPage) {
        AuthRepository.get(this).reviewAttempt(reviewAttemptId, new AuthRepository.Result<JsonObject>() {
            @Override public void success(JsonObject response) {
                if (isFinishing()) return;
                attempt = response;
                if (object(response, "submission") != null) {
                    submissionResult = object(response, "submission");
                    showPage(5);
                } else showPage(Math.max(1, Math.min(4, returnPage)));
            }
            @Override public void failure(String code, String message) {
                if (!isFinishing()) {
                    showPage(0);
                    addBody(message == null ? "Không khôi phục được lượt ôn." : message);
                }
            }
        });
    }

    private void renderDetail() {
        addTitle("Chi tiết ôn tập");
        addBody("Bài học: " + value(attempt, "lesson_title", "Bài đã hoàn thành"));
        addBody("Ôn đủ từ vựng, nghe hết audio và viết một câu theo tình huống.");
        JsonObject writing = object(attempt, "writing");
        JsonObject scenario = object(writing, "scenario");
        String context = value(scenario, "context", "");
        String instruction = value(scenario, "instruction", "");
        if (!context.isEmpty()) addBody(context);
        if (!instruction.isEmpty()) addBody(instruction);
        TextView begin = button("Bắt đầu ôn  →");
        begin.setOnClickListener(v -> showPage(2));
        column.addView(begin);
    }

    private void renderVocabulary() {
        addTitle("Ôn từ vựng");
        vocabulary = array(attempt, "vocabulary");
        restoreSeenDrafts();
        addBody("Đánh dấu từng từ sau khi ôn lại.");
        for (JsonElement value : vocabulary) {
            if (!value.isJsonObject()) continue;
            JsonObject item = value.getAsJsonObject();
            String id = string(item, "item_id");
            LinearLayout word = card();
            word.addView(text(value(item, "headword", "Từ vựng"), 17, 0xfff7f8ff, true));
            word.addView(text(value(item, "description_vi", value(item, "explanation_en", "")),
                14, 0xffc4cde8, false));
            word.addView(text(value(item, "example", ""), 13, 0xffb8c4e1, false));
            TextView seen = button(seenVocabulary.contains(id) ? "Đã ôn ✓" : "Đánh dấu đã ôn");
            seen.setEnabled(!seenVocabulary.contains(id));
            seen.setOnClickListener(v -> markSeen(id, seen));
            word.addView(seen);
            column.addView(word);
        }
        TextView next = button("Tiếp tục nghe  →");
        next.setEnabled(seenVocabulary.size() == vocabulary.size() && !vocabulary.isEmpty());
        next.setOnClickListener(v -> showPage(3));
        column.addView(next);
        status = addBody("");
    }

    private void markSeen(String itemId, TextView control) {
        control.setEnabled(false);
        JsonObject answer = new JsonObject(); answer.addProperty("seen", true);
        AuthRepository.get(this).saveReviewDraft(reviewAttemptId, "vocabulary", itemId, answer,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) {
                    seenVocabulary.add(itemId);
                    control.setText("Đã ôn ✓");
                    control.setEnabled(false);
                    status.setText("Đã lưu tiến độ từ vựng.");
                    if (seenVocabulary.size() == vocabulary.size()) {
                        View next = column.getChildAt(column.getChildCount() - 2);
                        if (next != null) next.setEnabled(true);
                    }
                }
                @Override public void failure(String code, String message) {
                    control.setEnabled(true);
                    status.setText(message == null ? "Không lưu được tiến độ." : message);
                }
            });
    }

    private void renderListening() {
        addTitle("Nghe ôn tập");
        JsonObject listening = object(attempt, "listening");
        audioAssetId = string(listening, "audio_asset_id");
        long duration = number(listening, "duration_seconds") * 1000L;
        TextView play = button(audioReady ? "▶ Phát audio" : "Tải audio ôn tập");
        play.setOnClickListener(v -> playReviewAudio(play));
        column.addView(play);
        status = addBody(audioReady ? "Audio đã tải. Hãy nghe đến hết." : "Audio bài học được phát từ máy chủ.");
        questions = array(listening, "questions");
        listeningInputs = new EditText[questions.size()];
        restoreDrafts("listening");
        for (int i = 0; i < questions.size(); i++) {
            JsonObject question = questions.get(i).getAsJsonObject();
            addBody("Câu " + (i + 1) + " · " + value(question, "question", value(question, "sentence", "Nghe và trả lời")));
            EditText answer = input("Nhập câu trả lời");
            listeningInputs[i] = answer;
            JsonObject draft = findDraft("listening", string(question, "question_id"));
            if (draft != null) answer.setText(value(draft, "answer", ""));
            attachDraftSave(answer, "listening", string(question, "question_id"), "answer");
            column.addView(answer);
        }
        TextView next = button("Tiếp tục viết  →");
        next.setOnClickListener(v -> saveListeningDrafts(0, next, duration));
        column.addView(next);
    }

    private void playReviewAudio(TextView control) {
        if (player != null && player.isPlaying()) {
            player.pause(); control.setText("▶ Tiếp tục audio"); return;
        }
        if (player != null) {
            player.start(); control.setText("Ⅱ Tạm dừng"); return;
        }
        control.setEnabled(false); status.setText("Đang tải audio…");
        AuthRepository.get(this).reviewAudio(reviewAttemptId, new AuthRepository.Result<File>() {
            @Override public void success(File file) {
                if (isFinishing() || page != 3) return;
                audioFile = file;
                try {
                    player = new MediaPlayer(); player.setDataSource(file.getAbsolutePath());
                    player.setOnPreparedListener(mp -> {
                        control.setEnabled(true); control.setText("Ⅱ Tạm dừng");
                        status.setText("Đang phát audio ôn tập…"); mp.start();
                    });
                    player.setOnCompletionListener(mp -> {
                        playedMs = Math.max(playedMs, mp.getDuration());
                        control.setText("▶ Phát lại"); control.setEnabled(true);
                        status.setText("Đã phát hết audio. Có thể tiếp tục.");
                    });
                    player.setOnErrorListener((mp, what, extra) -> {
                        control.setEnabled(true); status.setText("Không phát được audio ôn tập."); stopPlayer(); return true;
                    });
                    player.prepareAsync();
                } catch (Exception error) {
                    control.setEnabled(true); status.setText("Không phát được audio ôn tập."); stopPlayer();
                }
            }
            @Override public void failure(String code, String message) {
                control.setEnabled(true); status.setText(message == null ? "Không tải được audio." : message);
            }
        });
    }

    private void saveListeningDrafts(int index, TextView next, long requiredMs) {
        if (index == listeningInputs.length) {
            if (playedMs < requiredMs) {
                status.setText("Hãy phát hết audio trước khi tiếp tục."); return;
            }
            showPage(4); return;
        }
        JsonObject q = questions.get(index).getAsJsonObject();
        String answer = listeningInputs[index].getText().toString().trim();
        if (answer.isEmpty()) { listeningInputs[index].setError("Vui lòng nhập câu trả lời"); return; }
        JsonObject draft = new JsonObject(); draft.addProperty("answer", answer);
        AuthRepository.get(this).saveReviewDraft(reviewAttemptId, "listening",
            string(q, "question_id"), draft, new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) { saveListeningDrafts(index + 1, next, requiredMs); }
                @Override public void failure(String code, String message) { status.setText(message); }
            });
    }

    private void renderWriting() {
        addTitle("Viết một câu");
        JsonObject writing = object(attempt, "writing");
        JsonObject scenario = object(writing, "scenario");
        addBody(value(scenario, "context", "Tình huống ôn tập"));
        addBody(value(scenario, "instruction", "Viết một câu theo tình huống."));
        addBody("Từ mục tiêu: " + value(writing, "target_headword", "từ vựng đã học"));
        writingInput = input("Viết một câu tiếng Anh");
        JsonObject draft = findDraft("writing", string(writing, "prompt_id"));
        if (draft != null) writingInput.setText(value(draft, "answer", ""));
        attachDraftSave(writingInput, "writing", string(writing, "prompt_id"), "text");
        column.addView(writingInput);
        status = addBody("");
        TextView submit = button(submitting ? "Gửi lại bài ôn" : "Nộp bài ôn  →");
        submit.setOnClickListener(v -> submitReview(submit));
        column.addView(submit);
        if (submitting) writingInput.setEnabled(false);
    }

    private void submitReview(TextView control) {
        if (!submitting) {
            submittedWriting = writingInput.getText().toString().trim();
            if (submittedWriting.split("\\s+").length < 3) {
                writingInput.setError("Viết một câu hoàn chỉnh trước khi nộp."); return;
            }
            submittedListening = new String[listeningInputs.length];
            for (int i = 0; i < listeningInputs.length; i++)
                submittedListening[i] = listeningInputs[i].getText().toString().trim();
            control.setEnabled(false); status.setText("Đang lưu câu viết…");
            JsonObject draft = new JsonObject(); draft.addProperty("text", submittedWriting);
            String promptId = string(object(attempt, "writing"), "prompt_id");
            AuthRepository.get(this).saveReviewDraft(reviewAttemptId, "writing", promptId, draft,
                new AuthRepository.Result<JsonObject>() {
                    @Override public void success(JsonObject response) {
                        if (isFinishing()) return;
                        submitting = true; writingInput.setEnabled(false); control.setEnabled(true);
                        submitReview(control);
                    }
                    @Override public void failure(String code, String message) {
                        if (isFinishing()) return;
                        control.setEnabled(true); status.setText(message == null
                            ? "Không lưu được bản nháp. Hãy thử nộp lại." : message);
                    }
                });
            return;
        }
        JsonArray vocabAnswers = new JsonArray();
        for (JsonElement itemValue : vocabulary) {
            JsonObject item = itemValue.getAsJsonObject();
            JsonObject answer = new JsonObject(); answer.addProperty("item_id", string(item, "item_id"));
            answer.addProperty("seen", seenVocabulary.contains(string(item, "item_id")));
            vocabAnswers.add(answer);
        }
        JsonArray listeningAnswers = new JsonArray();
        for (int i = 0; i < questions.size(); i++) {
            JsonObject answer = new JsonObject();
            answer.addProperty("question_id", string(questions.get(i).getAsJsonObject(), "question_id"));
            answer.addProperty("answer", submittedListening[i]); listeningAnswers.add(answer);
        }
        String key = new LearningAttemptStore(this).getOrCreateSubmissionKey(reviewAttemptId, "review");
        control.setEnabled(false); status.setText("Đang nộp bài ôn…");
        AuthRepository.get(this).submitReview(reviewAttemptId, key, vocabAnswers, listeningAnswers,
            audioAssetId, playedMs, submittedWriting, new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) {
                    new LearningAttemptStore(ReviewFlowActivity.this).clearSubmissionKey(reviewAttemptId, "review");
                    submissionResult = response; submitting = false; showPage(5);
                }
                @Override public void failure(String code, String message) {
                    control.setEnabled(true);
                    if ("VALIDATION_ERROR".equals(code)) {
                        submitting = false; writingInput.setEnabled(true);
                    }
                    status.setText((message == null ? "Không nộp được bài ôn." : message)
                        + " Bạn có thể gửi lại cùng câu trả lời.");
                }
            });
    }

    private void renderResult() {
        addTitle("Kết quả ôn tập");
        if (submissionResult == null) {
            addBody("Chưa có xác nhận kết quả từ máy chủ.");
            return;
        }
        addBody("Đúng " + value(submissionResult, "correct", "0") + "/"
            + value(submissionResult, "total", "0") + " câu nghe.");
        addBody("Điểm mốc được cộng: " + value(submissionResult, "points_awarded", "0"));
        JsonObject writing = object(submissionResult, "writing");
        addBody("Câu viết: " + value(writing, "text", ""));
        addBody(Boolean.TRUE.equals(bool(writing, "target_used"))
            ? "Bạn đã dùng từ mục tiêu trong câu viết." : "Hãy thử dùng từ mục tiêu trong câu viết lần sau.");
        addBody("Transcript: " + value(submissionResult, "transcript", "Không có transcript."));
        TextView back = button("Về lịch ôn  →");
        back.setOnClickListener(v -> { submissionResult = null; reviewAttemptId = null; showPage(0); });
        column.addView(back);
    }

    private void loadReviewHistory() {
        showPage(6);
    }

    private void renderReviewHistory() {
        addTitle("Lịch sử ôn tập");
        status = addBody("Đang tải lịch sử ôn…");
        AuthRepository.get(this).reviewHistory(0, 50, new AuthRepository.Result<JsonObject>() {
            @Override public void success(JsonObject response) {
                if (isFinishing() || page != 6) return;
                column.removeView(status);
                JsonArray items = array(response, "items");
                if (items.isEmpty()) addBody("Chưa có lượt ôn nào.");
                for (JsonElement element : items) {
                    JsonObject item = element.getAsJsonObject();
                    addBody(value(item, "lesson_title", "Bài học") + " · "
                        + statusLabel(value(item, "status", "")) + " · " + value(item, "started_at", ""));
                }
            }
            @Override public void failure(String code, String message) {
                if (!isFinishing() && status != null) status.setText(message);
            }
        });
    }

    private void loadReminderPreference() {
        boolean enabled = ReviewReminderScheduler.isEnabled(this);
        status = addBody(enabled
            ? "Thông báo ôn tập đang bật. App sẽ nhắc lúc 9:00 vào ngày đến hạn."
            : "Bật thông báo để nhận nhắc vào ngày mốc ôn đến hạn.");
        TextView toggle = button(enabled ? "Tắt thông báo ôn tập" : "Bật thông báo ôn tập");
        toggle.setOnClickListener(v -> {
            if (ReviewReminderScheduler.isEnabled(ReviewFlowActivity.this)) {
                ReviewReminderScheduler.setEnabled(ReviewFlowActivity.this, false);
                status.setText("Đã tắt thông báo ôn tập.");
                toggle.setText("Bật thông báo ôn tập");
            } else if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, REQUEST_REVIEW_NOTIFICATIONS);
            } else {
                enableReviewNotifications(toggle);
            }
        });
        column.addView(toggle);
    }

    private void enableReviewNotifications(TextView toggle) {
        ReviewReminderScheduler.setEnabled(this, true);
        toggle.setText("Tắt thông báo ôn tập");
        if (status != null) status.setText("Đã bật. App sẽ nhắc lúc 9:00 vào ngày đến hạn.");
        AuthRepository.get(this).reviewMilestones(new AuthRepository.Result<JsonObject>() {
            @Override public void success(JsonObject response) {
                JsonArray items = array(response, "items");
                ReviewReminderScheduler.schedule(ReviewFlowActivity.this, items);
            }
            @Override public void failure(String code, String message) {
                if (status != null) status.setText("Thông báo đã bật; chưa tải được lịch để đặt nhắc.");
            }
        });
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_REVIEW_NOTIFICATIONS) return;
        View toggleView = column == null ? null : column.getChildAt(column.getChildCount() - 1);
        TextView toggle = toggleView instanceof TextView ? (TextView) toggleView : null;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            if (toggle != null) enableReviewNotifications(toggle);
        } else if (status != null) {
            status.setText("Chưa bật được thông báo. Cho phép thông báo cho ứng dụng trong Cài đặt Android để nhận nhắc.");
        }
    }

    private void attachDraftSave(EditText input, String kind, String itemId, String field) {
        if (itemId == null) return;
        input.addTextChangedListener(new TextWatcher() {
            private Runnable pending;
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (pending != null) handler.removeCallbacks(pending);
                String value = s.toString();
                pending = () -> {
                    JsonObject answer = new JsonObject(); answer.addProperty(field, value);
                    AuthRepository.get(ReviewFlowActivity.this).saveReviewDraft(reviewAttemptId,
                        kind, itemId, answer, new AuthRepository.Result<JsonObject>() {
                            @Override public void success(JsonObject response) { }
                            @Override public void failure(String code, String message) {
                                if (status != null && page > 0) status.setText(message);
                            }
                        });
                };
                handler.postDelayed(pending, 700L);
            }
            @Override public void afterTextChanged(Editable s) { }
        });
    }

    private void restoreSeenDrafts() {
        seenVocabulary.clear();
        JsonArray drafts = array(attempt, "drafts");
        for (JsonElement element : drafts) if (element.isJsonObject()) {
            JsonObject draft = element.getAsJsonObject();
            if ("vocabulary".equals(string(draft, "item_kind"))
                && bool(object(draft, "answer"), "seen")) seenVocabulary.add(string(draft, "item_id"));
        }
    }

    private void restoreDrafts(String kind) { /* individual drafts are resolved by findDraft */ }

    private JsonObject findDraft(String kind, String itemId) {
        if (itemId == null) return null;
        for (JsonElement element : array(attempt, "drafts")) if (element.isJsonObject()) {
            JsonObject draft = element.getAsJsonObject();
            if (kind.equals(string(draft, "item_kind")) && itemId.equals(string(draft, "item_id")))
                return object(draft, "answer");
        }
        return null;
    }

    private void addTitle(String value) { column.addView(text(value, 23, 0xfff8c957, true)); }
    private TextView addBody(String value) {
        TextView view = text(value == null ? "" : value, 14, 0xffc4cde8, false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2); params.topMargin = dp(10);
        column.addView(view, params); return view;
    }
    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12)); card.setBackgroundResource(R.drawable.state_card);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2); params.topMargin = dp(10);
        card.setLayoutParams(params); return card;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this); view.setText(value == null ? "" : value);
        view.setTextSize(size); view.setTextColor(color); if (bold) view.setTypeface(null, android.graphics.Typeface.BOLD); return view;
    }
    private TextView button(String value) {
        TextView view = text(value, 15, 0xff171a36, true); view.setGravity(android.view.Gravity.CENTER);
        view.setPadding(dp(12), dp(12), dp(12), dp(12)); view.setBackgroundResource(R.drawable.state_button);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(52)); params.topMargin = dp(12);
        view.setLayoutParams(params);
        return view;
    }
    private EditText input(String hint) {
        EditText field = new EditText(this); field.setHint(hint); field.setTextColor(0xfff7f8ff);
        field.setHintTextColor(0xff8993b6); field.setMinLines(1);
        field.setBackgroundResource(R.drawable.state_input);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2); params.topMargin = dp(8);
        field.setLayoutParams(params); return field;
    }
    private void stopPlayer() {
        if (player != null) { try { if (player.isPlaying()) player.stop(); } catch (Exception ignored) { }
            player.release(); player = null; }
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private JsonObject object(JsonObject source, String key) {
        JsonElement value = source == null ? null : source.get(key);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : null;
    }
    private JsonArray array(JsonObject source, String key) {
        JsonElement value = source == null ? null : source.get(key);
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
    }
    private String string(JsonObject source, String key) {
        JsonElement value = source == null ? null : source.get(key);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }
    private String value(JsonObject source, String key, String fallback) {
        String value = string(source, key); return value == null || value.isEmpty() ? fallback : value;
    }
    private long number(JsonObject source, String key) {
        try { return source != null && source.has(key) ? source.get(key).getAsLong() : 0; }
        catch (Exception ignored) { return 0; }
    }
    private boolean bool(JsonObject source, String key) {
        try { return source != null && source.has(key) && source.get(key).getAsBoolean(); }
        catch (Exception ignored) { return false; }
    }
    private String statusLabel(String value) {
        switch (value == null ? "" : value) {
            case "due_today": return "Đến hạn hôm nay";
            case "upcoming": return "Sắp đến hạn";
            case "completed": return "Đã hoàn thành";
            case "expired": return "Đã hết hạn";
            case "revoked": return "Nội dung đã bị thu hồi";
            default: return "Trạng thái chưa rõ";
        }
    }
    private int statusColor(String state) { return "due_today".equals(state) ? 0xfff8c957 : 0xff77e5c2; }

    private void navigateBack() {
        if (page == 6) { showPage(0); return; }
        if (page > 0 && page < 5) showPage(page - 1);
        else if (page == 5) { submissionResult = null; showPage(0); }
        else finish();
    }
    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null); stopPlayer(); super.onDestroy();
    }
}
